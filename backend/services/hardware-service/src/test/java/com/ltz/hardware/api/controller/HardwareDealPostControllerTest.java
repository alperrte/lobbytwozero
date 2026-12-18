package com.ltz.hardware.api.controller;

import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import static com.ltz.hardware.api.controller.HardwareProfileControllerTest.actor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
@AutoConfigureMockMvc
class HardwareDealPostControllerTest extends PostgresIntegrationSupport {
    private static final String BASE = "/api/v1/hardware/deal-posts";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    UUID author;
    UUID other;

    @BeforeEach
    void prepare() {
        author = UUID.randomUUID();
        other = UUID.randomUUID();
        jdbc.update("DELETE FROM hardware_deal_reports");
        jdbc.update("DELETE FROM hardware_deal_votes");
        jdbc.update("DELETE FROM hardware_deal_comments");
        jdbc.update("DELETE FROM hardware_deal_posts");
    }

    private Map<String, Object> deal(String title) {
        var body = new HashMap<String, Object>();
        body.put("category", "OTHER");
        body.put("title", title);
        body.put("body", "Kullanıcının paylaştığı kampanya açıklaması");
        return body;
    }

    private String write(Object value) { return json.writeValueAsString(value); }

    private UUID create(UUID who, String title) throws Exception {
        var out = mvc.perform(post(BASE).with(actor(who)).with(csrf()).contentType("application/json")
                .content(write(deal(title)))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(out).get("id").asText());
    }

    private UUID comment(UUID who, UUID postId, String text, UUID parent) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("body", text);
        if (parent != null) body.put("parentId", parent);
        var out = mvc.perform(post(BASE + "/" + postId + "/comments").with(actor(who)).with(csrf())
                .contentType("application/json").content(write(body))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(out).get("id").asText());
    }

    @Test
    void createsNonHardwarePostWithoutProductOrPriceAndHidesAuthorId() throws Exception {
        var out = mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json")
                .content(write(deal("Oyun indirimi var"))))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(jsonPath("$.category").value("OTHER")).andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.upvoteCount").value(0)).andExpect(jsonPath("$.newPrice").isEmpty())
                .andExpect(jsonPath("$.authorId").doesNotExist()).andReturn().getResponse().getContentAsString();
        assertThat(out).doesNotContain(author.toString());
    }

    @Test
    void acceptsOptionalPriceAndHttpsLinkAndMarksExpired() throws Exception {
        var body = deal("Fiyat düştü");
        body.put("sourceName", "Mağaza");
        body.put("sourceUrl", "https://shop.example.com/urun?id=1");
        body.put("oldPrice", 1000);
        body.put("newPrice", 799.90);
        body.put("currency", "TRY");
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json").content(write(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.newPrice").value(799.90))
                .andExpect(jsonPath("$.sourceUrl").value("https://shop.example.com/urun?id=1"))
                .andExpect(jsonPath("$.expired").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://shop.example.com", "javascript:alert(1)", "https://user:pw@shop.example.com",
            "https://127.0.0.1/x", "https://localhost/x", "https://intranet.local/x", "https://a.example.com/x y"})
    void rejectsUnsafeLinks(String url) throws Exception {
        var body = deal("Güvensiz link");
        body.put("sourceUrl", url);
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json").content(write(body)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsMarkupPriceWithoutCurrencyAndMissingCategory() throws Exception {
        var markup = deal("<script>alert(1)</script>");
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json").content(write(markup)))
                .andExpect(status().isBadRequest());
        var price = deal("Para birimsiz fiyat");
        price.put("newPrice", 10);
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json").content(write(price)))
                .andExpect(status().isBadRequest());
        var noCategory = deal("Kategorisiz gönderi");
        noCategory.remove("category");
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json").content(write(noCategory)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requiresAuthenticationAndRejectsDuplicateTitle() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        create(author, "Ayni baslik");
        mvc.perform(post(BASE).with(actor(author)).with(csrf()).contentType("application/json")
                .content(write(deal("AYNI baslik")))).andExpect(status().isConflict());
    }

    @Test
    void ownerOnlyUpdateAndDeleteWithVersionAndDeletedPostIsGone() throws Exception {
        var id = create(author, "Güncellenecek");
        var update = deal("Güncellendi");
        update.put("postVersion", 0);
        mvc.perform(put(BASE + "/" + id).with(actor(other)).with(csrf()).contentType("application/json")
                .content(write(update))).andExpect(status().isNotFound());
        mvc.perform(put(BASE + "/" + id).with(actor(author)).with(csrf()).contentType("application/json")
                .content(write(update))).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Güncellendi"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(put(BASE + "/" + id).with(actor(author)).with(csrf()).contentType("application/json")
                .content(write(update))).andExpect(status().isConflict());
        mvc.perform(delete(BASE + "/" + id).param("postVersion", "1").with(actor(other)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id).param("postVersion", "1").with(actor(author)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/" + id).with(actor(author))).andExpect(status().isNotFound());
        mvc.perform(get(BASE).with(actor(other))).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void votesAreIdempotentRevocableAndSelfVoteIsRejected() throws Exception {
        var id = create(author, "Oy verilecek");
        mvc.perform(put(BASE + "/" + id + "/vote").with(actor(author)).with(csrf())).andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(BASE + "/" + id + "/vote").with(actor(other)).with(csrf())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.voted").value(true)).andExpect(jsonPath("$.upvoteCount").value(1));
        }
        mvc.perform(get(BASE + "/" + id).with(actor(other))).andExpect(jsonPath("$.viewerVoted").value(true));
        mvc.perform(delete(BASE + "/" + id + "/vote").with(actor(other)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.voted").value(false)).andExpect(jsonPath("$.upvoteCount").value(0));
        mvc.perform(delete(BASE + "/" + id + "/vote").with(actor(other)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.upvoteCount").value(0));
    }

    @Test
    void linkPreviewRequiresSessionCsrfAndSupportedHttpsLink() throws Exception {
        var unsupported = write(Map.of("url", "https://shop.example.com/a"));
        mvc.perform(post(BASE + "/link-preview").with(csrf()).contentType("application/json").content(unsupported))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/link-preview").with(actor(author)).contentType("application/json").content(unsupported))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/link-preview").with(actor(author)).with(csrf()).contentType("application/json")
                .content(unsupported)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNSUPPORTED_HOST"))
                .andExpect(jsonPath("$.title").isEmpty()).andExpect(header().string("Cache-Control", "no-store, private"));
        for (var url : new String[] {"", "http://itopya.com/a", "https://169.254.169.254/latest", "https://localhost/a"}) {
            mvc.perform(post(BASE + "/link-preview").with(actor(author)).with(csrf()).contentType("application/json")
                    .content(write(Map.of("url", url)))).andExpect(status().isBadRequest());
        }
    }

    @Test
    void downvoteIsCountedSeparatelyAndDirectionSwitchMovesTheSameVote() throws Exception {
        var id = create(author, "Yönlü oy alacak");
        mvc.perform(put(BASE + "/" + id + "/vote").param("direction", "DOWN").with(actor(author)).with(csrf()))
                .andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(BASE + "/" + id + "/vote").param("direction", "DOWN").with(actor(other)).with(csrf()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.voted").value(false))
                    .andExpect(jsonPath("$.viewerVote").value("DOWN"))
                    .andExpect(jsonPath("$.upvoteCount").value(0)).andExpect(jsonPath("$.downvoteCount").value(1));
        }
        mvc.perform(get(BASE + "/" + id).with(actor(other))).andExpect(jsonPath("$.viewerVote").value("DOWN"))
                .andExpect(jsonPath("$.viewerVoted").value(false)).andExpect(jsonPath("$.downvoteCount").value(1));
        assertThat(jdbc.queryForObject("SELECT popularity_score FROM hardware_deal_posts WHERE id = ?", Integer.class, id))
                .isEqualTo(-2);
        mvc.perform(put(BASE + "/" + id + "/vote").param("direction", "UP").with(actor(other)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.viewerVote").value("UP"))
                .andExpect(jsonPath("$.upvoteCount").value(1)).andExpect(jsonPath("$.downvoteCount").value(0));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM hardware_deal_votes WHERE post_id = ?", Integer.class, id))
                .isEqualTo(1);
        mvc.perform(delete(BASE + "/" + id + "/vote").with(actor(other)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerVote").isEmpty())
                .andExpect(jsonPath("$.upvoteCount").value(0)).andExpect(jsonPath("$.downvoteCount").value(0));
        mvc.perform(put(BASE + "/" + id + "/vote").param("direction", "SIDEWAYS").with(actor(other)).with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sortsPopularAndCommentedWithStableTieBreakAndFiltersByCategoryAndQuery() throws Exception {
        var quiet = create(author, "Sessiz kampanya");
        var loved = create(author, "Sevilen kampanya");
        var talked = create(author, "Konuşulan kampanya");
        mvc.perform(put(BASE + "/" + loved + "/vote").with(actor(other)).with(csrf())).andExpect(status().isOk());
        comment(other, talked, "Birinci yorum", null);
        comment(other, talked, "İkinci yorum", null);
        mvc.perform(get(BASE).param("sort", "POPULAR").with(actor(other))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(talked.toString()))
                .andExpect(jsonPath("$.items[1].id").value(loved.toString()))
                .andExpect(jsonPath("$.items[2].id").value(quiet.toString()));
        mvc.perform(get(BASE).param("sort", "COMMENTED").with(actor(other)))
                .andExpect(jsonPath("$.items[0].id").value(talked.toString()));
        mvc.perform(get(BASE).param("sort", "NEW").with(actor(other)))
                .andExpect(jsonPath("$.items[0].id").value(talked.toString()));
        mvc.perform(get(BASE).param("q", "sevilen").with(actor(other))).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(BASE).param("q", "%").with(actor(other))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(BASE).param("category", "GAMES").with(actor(other))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(BASE).param("size", "2").param("page", "1").with(actor(other)))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get(BASE).param("size", "51").with(actor(other))).andExpect(status().isBadRequest());
    }

    @Test
    void commentsAndOneLevelRepliesWithCountersAndOwnerDelete() throws Exception {
        var id = create(author, "Yorumlanacak");
        var root = comment(other, id, "Kök yorum", null);
        var reply = comment(author, id, "Yanıt", root);
        mvc.perform(post(BASE + "/" + id + "/comments").with(actor(other)).with(csrf()).contentType("application/json")
                .content(write(Map.of("body", "Derin yanıt", "parentId", reply)))).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/" + id + "/comments").with(actor(other)).with(csrf()).contentType("application/json")
                .content(write(Map.of("body", "Başka gönderi", "parentId", UUID.randomUUID()))))
                .andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/" + id).with(actor(other))).andExpect(jsonPath("$.commentCount").value(2));
        mvc.perform(get(BASE + "/" + id + "/comments").with(actor(other))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].mine").value(true))
                .andExpect(jsonPath("$.items[0].replies[0].body").value("Yanıt"))
                .andExpect(jsonPath("$.items[0].replies[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].authorId").value(other.toString()))
                .andExpect(jsonPath("$.items[0].replies[0].authorId").value(author.toString()));
        mvc.perform(delete(BASE + "/" + id + "/comments/" + root).param("commentVersion", "0").with(actor(author))
                .with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id + "/comments/" + root).param("commentVersion", "0").with(actor(other))
                .with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/" + id + "/comments").with(actor(other)))
                .andExpect(jsonPath("$.items[0].deleted").value(true)).andExpect(jsonPath("$.items[0].body").isEmpty())
                .andExpect(jsonPath("$.items[0].authorId").isEmpty())
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].replies.length()").value(1))
                .andExpect(jsonPath("$.items[0].replies[0].authorId").value(author.toString()));
        mvc.perform(get(BASE + "/" + id).with(actor(other))).andExpect(jsonPath("$.commentCount").value(1));
    }

    @Test
    void reportsRejectSelfAndDuplicates() throws Exception {
        var id = create(author, "Raporlanacak");
        var commentId = comment(author, id, "Yorum", null);
        var report = write(Map.of("reason", "SPAM", "details", "Reklam içeriyor"));
        mvc.perform(post(BASE + "/" + id + "/reports").with(actor(author)).with(csrf()).contentType("application/json")
                .content(report)).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/" + id + "/reports").with(actor(other)).with(csrf()).contentType("application/json")
                .content(report)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(post(BASE + "/" + id + "/reports").with(actor(other)).with(csrf()).contentType("application/json")
                .content(report)).andExpect(status().isConflict());
        mvc.perform(post(BASE + "/" + id + "/comments/" + commentId + "/reports").with(actor(other)).with(csrf())
                .contentType("application/json").content(report)).andExpect(status().isCreated());
        mvc.perform(post(BASE + "/" + id + "/comments/" + commentId + "/reports").with(actor(other)).with(csrf())
                .contentType("application/json").content(report)).andExpect(status().isConflict());
    }
}
