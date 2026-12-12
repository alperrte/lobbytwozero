package com.ltz.lfp.infrastructure.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ltz.lfp.application.port.ServiceTokenPort;
import com.ltz.lfp.application.port.ServiceTokenUnavailableException;

/** GAME-26: Game karar sorgusu. Yalnız kalıcı COMMITTED/ABORTED kararı döner; geri kalan her durum "karar yok"tur. */
class GameIdentityDecisionClientTest {
    private static final UUID OPERATION = UUID.randomUUID();
    private static final UUID SOURCE = UUID.randomUUID();
    private static final UUID TARGET = UUID.randomUUID();
    private static final String URL = "http://game.test/internal/v1/game-identity/operations/" + OPERATION + "/decision";
    private MockRestServiceServer server;
    private ServiceTokenPort tokens;
    private GameIdentityDecisionClient client;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        tokens = mock(ServiceTokenPort.class);
        when(tokens.tokenFor("game-service")).thenReturn("service-token");
        client = new GameIdentityDecisionClient(builder, tokens, "http://game.test");
    }

    private String body(String state, Integer version) {
        return "{\"contractVersion\":1,\"operationId\":\"" + OPERATION + "\",\"kind\":\"REASSIGN\",\"sourceGameId\":\"" + SOURCE
                + "\",\"targetGameId\":\"" + TARGET + "\",\"participants\":[\"lfp-service\"],\"state\":\"" + state + "\""
                + (version == null ? "" : ",\"decisionVersion\":" + version) + ",\"unknownField\":true}";
    }

    @Test
    void confirmedDecisionIsReturnedWithServiceTokenForGameAudience() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET)).andExpect(header("Authorization", "Bearer service-token"))
                .andRespond(withSuccess(body("COMMITTED", 2), MediaType.APPLICATION_JSON));
        var decision = client.decision(OPERATION).orElseThrow();
        assertEquals("COMMITTED", decision.state());
        assertEquals(2, decision.decisionVersion());
        assertEquals(SOURCE, decision.sourceGameId());
        assertTrue(decision.participants().contains("lfp-service"));
        server.verify();
    }

    @Test
    void pendingNotFoundErrorsAndBrokenBodiesMeanNoDecision() {
        assertNoDecision(withSuccess(body("PENDING", null), MediaType.APPLICATION_JSON));
        assertNoDecision(withStatus(HttpStatus.NOT_FOUND));
        assertNoDecision(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertNoDecision(withException(new java.io.IOException("down")));
        assertNoDecision(withSuccess(body("ABORTED", null), MediaType.APPLICATION_JSON)); // sürümsüz
        assertNoDecision(withSuccess(body("ABORTED", 0), MediaType.APPLICATION_JSON));
        assertNoDecision(withSuccess(body("ABORTED", 1).replace(OPERATION.toString(), UUID.randomUUID().toString()),
                MediaType.APPLICATION_JSON)); // başka operasyonun kararı
        assertNoDecision(withSuccess("null", MediaType.APPLICATION_JSON));
    }

    private void assertNoDecision(org.springframework.test.web.client.ResponseCreator response) {
        server.reset();
        server.expect(requestTo(URL)).andRespond(response);
        assertTrue(client.decision(OPERATION).isEmpty());
        server.verify();
    }

    @Test
    void withoutAServiceTokenNothingIsCalled() {
        when(tokens.tokenFor("game-service")).thenThrow(new ServiceTokenUnavailableException("yok"));
        assertTrue(client.decision(OPERATION).isEmpty());
        server.verify(); // beklenen çağrı yok: hiçbir istek gitmedi
    }
}
