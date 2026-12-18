package com.ltz.performance.infrastructure.client;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Yazar görünürlüğü istemcisinin kapalı başarısızlık davranışı. User YEREL SAPMADIR ({@link PerformancePeerDoubles});
 * gerçek User entegrasyonu değildir.
 */
class UserServiceAuthorDirectoryTest {
    private static final String BEARER = "Bearer test-token";
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final UserServiceAuthorDirectory directory = directory(URI.create(PerformancePeerDoubles.origin()));

    private static UserServiceAuthorDirectory directory(URI user) {
        var any = URI.create("http://127.0.0.1:9");
        return new UserServiceAuthorDirectory(new PerformanceClientProperties(any, any, user, TIMEOUT, TIMEOUT),
                JsonMapper.builder().build());
    }

    @AfterEach
    void reset() { PerformancePeerDoubles.resetBehaviour(); }

    @Test
    void returnsOnlyAuthorsUserListsForTheViewerAndForwardsTheBearer() {
        var shown = UUID.randomUUID();
        var hidden = UUID.randomUUID();
        PerformancePeerDoubles.hideUser(hidden);
        assertThat(directory.visibleAuthors(BEARER, Arrays.asList(shown, hidden, shown, null))).containsExactly(shown);
        assertThat(PerformancePeerDoubles.lastUserAuthorization()).isEqualTo(BEARER);
        assertThat(PerformancePeerDoubles.userCalls()).isEqualTo(1);
    }

    @Test
    void asksInChunksOfFifty() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < UserServiceAuthorDirectory.BATCH_LIMIT + 1; i++) ids.add(UUID.randomUUID());
        assertThat(directory.visibleAuthors(BEARER, ids)).containsExactlyInAnyOrderElementsOf(ids);
        assertThat(PerformancePeerDoubles.userCalls()).isEqualTo(2);
    }

    @Test
    void skipsTheCallWithoutAuthorsOrWithoutABearer() {
        var author = UUID.randomUUID();
        assertThat(directory.visibleAuthors(BEARER, List.of())).isEmpty();
        assertThat(directory.visibleAuthors(null, List.of(author))).isEmpty();
        assertThat(directory.visibleAuthors("Basic abc", List.of(author))).isEmpty();
        assertThat(PerformancePeerDoubles.userCalls()).isZero();
    }

    @Test
    void failsClosedOnErrorStatusBrokenBodyOrUnexpectedShape() {
        var author = UUID.randomUUID();
        var stranger = UUID.randomUUID();
        for (var forced : new String[][] {
                {"503", null},
                {"200", "{bozuk"},
                {"200", "{\"items\":{}}"},
                {"200", "{\"items\":[{\"userId\":\"uuid-degil\"}]}"}}) {
            PerformancePeerDoubles.forceUser(Integer.parseInt(forced[0]), forced[1]);
            assertThat(directory.visibleAuthors(BEARER, List.of(author))).as(forced[0] + " " + forced[1]).isEmpty();
        }
        // Sayı olarak gelen kimlik ve sorulmamış kimlik görünür sayılmaz; sorulan geçerli kimlik sayılır.
        PerformancePeerDoubles.forceUser(200, "{\"items\":[{\"userId\":42},{\"userId\":\"" + stranger + "\"},{\"userId\":\""
                + author + "\"}]}");
        assertThat(directory.visibleAuthors(BEARER, List.of(author))).containsExactly(author);
    }

    @Test
    void failsClosedWhenUserIsUnreachable() {
        var closed = directory(URI.create("http://127.0.0.1:9"));
        assertThat(closed.visibleAuthors(BEARER, List.of(UUID.randomUUID()))).isEmpty();
    }
}
