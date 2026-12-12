package com.ltz.game.infrastructure.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.game.application.port.GameIdentityParticipantPort;
import com.ltz.game.application.port.ServiceTokenPort;
import com.ltz.game.domain.exception.ServiceTokenUnavailableException;
import com.ltz.game.infrastructure.config.GameIdentityCoordinationProperties;
import com.ltz.game.infrastructure.config.GameRatingConfiguration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Game → katılımcı iç uçları ({@code /internal/v1/game-identity/operations/{id}/prepare|finalize}). Token hedef servisin audience'ı
 * ile alınır (kapsamlar Auth'ta tanımlıdır). Retry yoktur; yeniden deneme kalıcı teslim işçisinindir. 200 yanıtı, sözleşmedeki
 * her alan beklenenle eşleşmedikçe başarı sayılmaz. Günlüklere yanıt gövdesi, token ya da kimlik yazılmaz.
 */
public class GameIdentityParticipantClient implements GameIdentityParticipantPort {
    private static final Logger LOG = LoggerFactory.getLogger(GameIdentityParticipantClient.class);
    private static final String PATH = String.join("/", "", "internal", "v1", "game-identity", "operations", "{id}", "{action}");
    private static final String BAD_RESPONSE = "PARTICIPANT_BAD_RESPONSE";
    private static final int CONTRACT_VERSION = 1;

    private final ServiceTokenPort tokens;
    private final Function<String, RestClient> factory;
    private final Map<String, RestClient> clients = new ConcurrentHashMap<>();

    public GameIdentityParticipantClient(RestClient.Builder builder, ServiceTokenPort tokens,
            GameIdentityCoordinationProperties properties) {
        this(tokens, name -> GameRatingConfiguration.restClient(builder, properties.urlOf(name), properties.connectTimeout(),
                properties.readTimeout()));
    }

    /** Katılımcı adından RestClient üreten fabrika; testlerde sahte sunucuya bağlanır. */
    GameIdentityParticipantClient(ServiceTokenPort tokens, Function<String, RestClient> factory) {
        this.tokens = tokens;
        this.factory = factory;
    }

    record PrepareRequest(int contractVersion, String kind, UUID sourceGameId, UUID targetGameId) { }

    record FinalizeRequest(int contractVersion, String kind, UUID sourceGameId, UUID targetGameId, String decision, int decisionVersion) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Reference(UUID gameId, Long count) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ParticipantResponse(Integer contractVersion, UUID operationId, String participant, String state, String kind,
            UUID sourceGameId, UUID targetGameId, List<Reference> references) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Problem(String code) { }

    @Override
    public PrepareOutcome prepare(String participant, Body body) {
        String token;
        try {
            token = tokens.tokenFor(participant);
        } catch (ServiceTokenUnavailableException _) {
            return PrepareOutcome.failed("SERVICE_TOKEN_UNAVAILABLE");
        }
        try {
            var response = client(participant).post().uri(PATH, body.operationId(), "prepare")
                    .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                    .body(new PrepareRequest(CONTRACT_VERSION, body.kind(), body.sourceGameId(), body.targetGameId()))
                    .retrieve().toEntity(ParticipantResponse.class);
            return response.getStatusCode().value() == 200 && validPrepared(participant, body, response.getBody())
                    ? PrepareOutcome.prepared() : PrepareOutcome.failed(BAD_RESPONSE);
        } catch (RestClientResponseException error) {
            return prepareFailure(participant, error);
        } catch (RestClientException _) {
            return PrepareOutcome.failed("PARTICIPANT_UNAVAILABLE");
        }
    }

    @Override
    public boolean finalizeDecision(String participant, Body body, String decision, int decisionVersion) {
        String token;
        try {
            token = tokens.tokenFor(participant);
        } catch (ServiceTokenUnavailableException _) {
            return false;
        }
        try {
            var response = client(participant).post().uri(PATH, body.operationId(), "finalize")
                    .headers(headers -> headers.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                    .body(new FinalizeRequest(CONTRACT_VERSION, body.kind(), body.sourceGameId(), body.targetGameId(), decision,
                            decisionVersion))
                    .retrieve().toEntity(ParticipantResponse.class);
            ParticipantResponse result = response.getBody();
            return response.getStatusCode().value() == 200 && result != null && body.operationId().equals(result.operationId())
                    && participant.equals(result.participant()) && decision.equals(result.state());
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 401 || error.getStatusCode().value() == 403) {
                tokens.invalidate(participant);
            }
            LOG.warn("Katılımcı finalize çağrısını kabul etmedi (HTTP {}); teslim yeniden denenecek.", error.getStatusCode().value());
            return false;
        } catch (RestClientException _) {
            return false;
        }
    }

    private PrepareOutcome prepareFailure(String participant, RestClientResponseException error) {
        int status = error.getStatusCode().value();
        if (status == 401 || status == 403) {
            tokens.invalidate(participant);
            return PrepareOutcome.failed("PARTICIPANT_AUTH_" + status);
        }
        if (status == 409) {
            Problem problem = problem(error);
            return PrepareOutcome.rejected(problem == null || problem.code() == null ? "PARTICIPANT_CONFLICT"
                    : safeCode(problem.code()));
        }
        return PrepareOutcome.failed(status >= 500 ? "PARTICIPANT_UNAVAILABLE" : BAD_RESPONSE);
    }

    private static Problem problem(RestClientResponseException error) {
        try {
            return error.getResponseBodyAs(Problem.class);
        } catch (RestClientException _) {
            return null;
        }
    }

    /** Katılımcıdan gelen kod kalıcı kayda yazılır; yalnız büyük harf/rakam/alt çizgi ve 64 karaktere kadar kabul edilir. */
    private static String safeCode(String code) {
        return code.matches("[A-Z][A-Z0-9_]{0,63}") ? code : "PARTICIPANT_CONFLICT";
    }

    private static boolean validPrepared(String participant, Body body, ParticipantResponse result) {
        if (result == null || result.contractVersion() == null || result.contractVersion() != CONTRACT_VERSION
                || !body.operationId().equals(result.operationId()) || !participant.equals(result.participant())
                || !"PREPARED".equals(result.state()) || result.references() == null || result.references().size() != 2) {
            return false;
        }
        boolean source = false;
        boolean target = false;
        for (Reference reference : result.references()) {
            if (reference.count() == null || reference.count() != 0) {
                return false;
            }
            source |= body.sourceGameId().equals(reference.gameId());
            target |= body.targetGameId().equals(reference.gameId());
        }
        return source && target;
    }

    private RestClient client(String participant) {
        return clients.computeIfAbsent(participant, factory);
    }
}
