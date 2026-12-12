package com.ltz.game.infrastructure.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ltz.game.application.port.GameIdentityParticipantPort.Body;
import com.ltz.game.application.port.GameIdentityParticipantPort.PrepareResult;
import com.ltz.game.application.port.ServiceTokenPort;
import com.ltz.game.domain.exception.ServiceTokenUnavailableException;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

/** GAME-26: Game → katılımcı çağrıları. 200 yanıtı yalnız her alan beklenenle eşleşirse başarıdır; geri kalan her durum başarısızlıktır. */
class GameIdentityParticipantClientTest {
    private static final UUID OPERATION = UUID.randomUUID();
    private static final UUID SOURCE = UUID.randomUUID();
    private static final UUID TARGET = UUID.randomUUID();
    private static final String PARTICIPANT = "library-service";
    private static final String PREPARE_URL = "http://participant.test/internal/v1/game-identity/operations/" + OPERATION + "/prepare";
    private static final String FINALIZE_URL = "http://participant.test/internal/v1/game-identity/operations/" + OPERATION + "/finalize";
    private final Body body = new Body(OPERATION, "REASSIGN", SOURCE, TARGET);
    private MockRestServiceServer server;
    private ServiceTokenPort tokens;
    private GameIdentityParticipantClient client;

    @BeforeEach void setup() {
        var builder = RestClient.builder().baseUrl("http://participant.test");
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient rest = builder.build();
        tokens = mock(ServiceTokenPort.class);
        when(tokens.tokenFor(PARTICIPANT)).thenReturn("service-token");
        client = new GameIdentityParticipantClient(tokens, name -> rest);
    }

    private String prepared(String participant, String state, long sourceCount, long targetCount, UUID operation, int version) {
        return "{\"contractVersion\":" + version + ",\"operationId\":\"" + operation + "\",\"participant\":\"" + participant
                + "\",\"state\":\"" + state + "\",\"references\":[{\"gameId\":\"" + SOURCE + "\",\"count\":" + sourceCount
                + "},{\"gameId\":\"" + TARGET + "\",\"count\":" + targetCount + "}],\"extra\":true}";
    }

    private String valid() { return prepared(PARTICIPANT, "PREPARED", 0, 0, OPERATION, 1); }

    private void expectPrepare(ResponseCreator response) {
        server.reset();
        server.expect(requestTo(PREPARE_URL)).andRespond(response);
    }

    @Test void validPreparedResponseSendsTheContractBodyWithTheServiceToken() {
        server.expect(requestTo(PREPARE_URL)).andExpect(method(HttpMethod.POST)).andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(jsonPath("$.contractVersion").value(1)).andExpect(jsonPath("$.kind").value("REASSIGN"))
                .andExpect(jsonPath("$.sourceGameId").value(SOURCE.toString())).andExpect(jsonPath("$.targetGameId").value(TARGET.toString()))
                .andRespond(withSuccess(valid(), MediaType.APPLICATION_JSON));
        assertEquals(PrepareResult.PREPARED, client.prepare(PARTICIPANT, body).result());
        server.verify();
    }

    @Test void incompleteOrInconsistentSuccessBodiesAreNeverSuccess() {
        for (String broken : new String[] {prepared("other-service", "PREPARED", 0, 0, OPERATION, 1),
            prepared(PARTICIPANT, "COMMITTED", 0, 0, OPERATION, 1), prepared(PARTICIPANT, "PREPARED", 1, 0, OPERATION, 1),
            prepared(PARTICIPANT, "PREPARED", 0, 3, OPERATION, 1), prepared(PARTICIPANT, "PREPARED", 0, 0, UUID.randomUUID(), 1),
            prepared(PARTICIPANT, "PREPARED", 0, 0, OPERATION, 2), "{}", "null",
            valid().replace(TARGET.toString(), SOURCE.toString()),
            "{\"contractVersion\":1,\"operationId\":\"" + OPERATION + "\",\"participant\":\"" + PARTICIPANT
                    + "\",\"state\":\"PREPARED\",\"references\":[]}",
            valid().replace("\"count\":0", "\"count\":null")}) {
            expectPrepare(withSuccess(broken, MediaType.APPLICATION_JSON));
            var outcome = client.prepare(PARTICIPANT, body);
            assertEquals(PrepareResult.FAILED, outcome.result(), broken);
            assertEquals("PARTICIPANT_BAD_RESPONSE", outcome.error());
        }
    }

    @Test void conflictsAreRejectionsWithTheParticipantsOwnSafeCode() {
        expectPrepare(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"status\":409,\"code\":\"GAME_REFERENCES_EXIST\"}"));
        var outcome = client.prepare(PARTICIPANT, body);
        assertEquals(PrepareResult.REJECTED, outcome.result());
        assertEquals("GAME_REFERENCES_EXIST", outcome.error());
        expectPrepare(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"code\":\"GAME_IDENTITY_OPERATION_IN_PROGRESS\"}"));
        assertEquals("GAME_IDENTITY_OPERATION_IN_PROGRESS", client.prepare(PARTICIPANT, body).error());
        for (String unsafe : new String[] {"{\"code\":\"lower-case and spaces\"}", "{}", "not json", ""}) {
            expectPrepare(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON).body(unsafe));
            var rejected = client.prepare(PARTICIPANT, body);
            assertEquals(PrepareResult.REJECTED, rejected.result());
            assertEquals("PARTICIPANT_CONFLICT", rejected.error());
        }
    }

    @Test void authFailuresDiscardTheCachedTokenAndServerErrorsAreUnavailable() {
        for (HttpStatus status : new HttpStatus[] {HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN}) {
            expectPrepare(withStatus(status));
            var outcome = client.prepare(PARTICIPANT, body);
            assertEquals(PrepareResult.FAILED, outcome.result());
            assertEquals("PARTICIPANT_AUTH_" + status.value(), outcome.error());
        }
        verify(tokens, times(2)).invalidate(PARTICIPANT);
        for (ResponseCreator response : new ResponseCreator[] {withStatus(HttpStatus.INTERNAL_SERVER_ERROR),
            withStatus(HttpStatus.SERVICE_UNAVAILABLE), withException(new IOException("down"))}) {
            expectPrepare(response);
            var outcome = client.prepare(PARTICIPANT, body);
            assertEquals(PrepareResult.FAILED, outcome.result());
            assertEquals("PARTICIPANT_UNAVAILABLE", outcome.error());
        }
        expectPrepare(withStatus(HttpStatus.BAD_REQUEST));
        assertEquals("PARTICIPANT_BAD_RESPONSE", client.prepare(PARTICIPANT, body).error());
    }

    @Test void withoutAServiceTokenNothingIsSent() {
        when(tokens.tokenFor(PARTICIPANT)).thenThrow(new ServiceTokenUnavailableException("yok"));
        var outcome = client.prepare(PARTICIPANT, body);
        assertEquals(PrepareResult.FAILED, outcome.result());
        assertEquals("SERVICE_TOKEN_UNAVAILABLE", outcome.error());
        assertFalse(client.finalizeDecision(PARTICIPANT, body, "ABORTED", 1));
        server.verify();
    }

    @Test void finalizeIsAcknowledgedOnlyByAMatchingTerminalState() {
        server.expect(requestTo(FINALIZE_URL)).andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(jsonPath("$.decision").value("COMMITTED")).andExpect(jsonPath("$.decisionVersion").value(2))
                .andRespond(withSuccess(prepared(PARTICIPANT, "COMMITTED", 0, 0, OPERATION, 1), MediaType.APPLICATION_JSON));
        assertTrue(client.finalizeDecision(PARTICIPANT, body, "COMMITTED", 2));
        server.verify();
        for (String broken : new String[] {prepared(PARTICIPANT, "ABORTED", 0, 0, OPERATION, 1),
            prepared("other-service", "COMMITTED", 0, 0, OPERATION, 1), prepared(PARTICIPANT, "COMMITTED", 0, 0, UUID.randomUUID(), 1),
            "null"}) {
            server.reset();
            server.expect(requestTo(FINALIZE_URL)).andRespond(withSuccess(broken, MediaType.APPLICATION_JSON));
            assertFalse(client.finalizeDecision(PARTICIPANT, body, "COMMITTED", 1), broken);
        }
    }

    @Test void finalizeFailuresStayUnacknowledgedSoTheDurableQueueRetries() {
        for (ResponseCreator response : new ResponseCreator[] {withStatus(HttpStatus.CONFLICT), withStatus(HttpStatus.SERVICE_UNAVAILABLE),
            withStatus(HttpStatus.UNAUTHORIZED), withStatus(HttpStatus.FORBIDDEN), withException(new IOException("down"))}) {
            server.reset();
            server.expect(requestTo(FINALIZE_URL)).andRespond(response);
            assertFalse(client.finalizeDecision(PARTICIPANT, body, "ABORTED", 1));
        }
        verify(tokens, times(2)).invalidate(PARTICIPANT);
    }
}
