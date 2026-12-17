package com.ltz.hardware.api.controller;

import com.ltz.hardware.application.service.DealImageSanitizer;
import com.ltz.hardware.application.service.DealImageSanitizerTest;
import com.ltz.hardware.infrastructure.persistence.PostgresIntegrationSupport;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import static com.ltz.hardware.api.controller.HardwareProfileControllerTest.actor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
@AutoConfigureMockMvc
class HardwareDealImageControllerTest extends PostgresIntegrationSupport {
    private static final String BASE = "/api/v1/hardware/deal-posts";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired DealImageSanitizer sanitizer;
    @Autowired MultipartProperties multipart;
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

    private UUID createPost(UUID who) throws Exception {
        var body = Map.of("category", "OTHER", "title", "Görselli kampanya",
                "body", "Kullanıcının paylaştığı kampanya açıklaması");
        var out = mvc.perform(post(BASE).with(actor(who)).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(body))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.image").isEmpty()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(out).get("id").asText());
    }

    private MockMultipartHttpServletRequestBuilder upload(UUID id, String type, byte[] bytes) {
        return multipart(HttpMethod.PUT, BASE + "/" + id + "/image").file(new MockMultipartFile("file", "x", type, bytes));
    }

    private int storedImages() {
        return jdbc.queryForObject("SELECT count(*) FROM hardware_deal_post_images", Integer.class);
    }

    /** Kampanya görseli sınırı 2 MiB, istek sınırı 2560 KiB kalır; üç bileşen aynı ayardan beslenir. */
    @Test
    void uploadLimitsComeFromOneConfiguration() {
        assertThat(multipart.getMaxFileSize().toBytes()).isEqualTo(2L * 1024 * 1024);
        assertThat(multipart.getMaxRequestSize().toBytes()).isEqualTo(2560L * 1024);
        assertThat(sanitizer.maxBytes()).isEqualTo(2 * 1024 * 1024);
    }

    @Test
    void ownerAddsReplacesReadsAndRemovesImage() throws Exception {
        var id = createPost(author);
        mvc.perform(upload(id, "image/png", DealImageSanitizerTest.image("png", 32, 16)).with(actor(author)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.width").value(32)).andExpect(jsonPath("$.height").value(16))
                .andExpect(jsonPath("$.mimeType").value("image/png")).andExpect(jsonPath("$.version").value(0));
        mvc.perform(upload(id, "image/jpeg", DealImageSanitizerTest.image("jpeg", 20, 20)).with(actor(author)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.mimeType").value("image/jpeg"));
        mvc.perform(get(BASE + "/" + id).with(actor(other))).andExpect(jsonPath("$.image.width").value(20));
        mvc.perform(get(BASE).with(actor(other))).andExpect(jsonPath("$.items[0].image.version").value(1));
        var bytes = mvc.perform(get(BASE + "/" + id + "/image").with(actor(other))).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(bytes).isNotEmpty();
        mvc.perform(delete(BASE + "/" + id + "/image").with(actor(author)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(BASE + "/" + id + "/image").with(actor(author)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/" + id + "/image").with(actor(author))).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/" + id).with(actor(author))).andExpect(jsonPath("$.image").isEmpty());
    }

    @Test
    void otherUsersCannotReplaceOrDeleteAndGuestsAreRejected() throws Exception {
        var id = createPost(author);
        var png = DealImageSanitizerTest.image("png", 8, 8);
        mvc.perform(upload(id, "image/png", png).with(actor(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id + "/image").with(actor(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(upload(id, "image/png", png).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/" + id + "/image")).andExpect(status().isUnauthorized());
        mvc.perform(upload(id, "image/png", png).with(actor(author))).andExpect(status().isForbidden());
        assertThat(storedImages()).isZero();
    }

    @Test
    void rejectsInvalidTypesOversizeAndSvgWithoutStoringAnything() throws Exception {
        var id = createPost(author);
        mvc.perform(upload(id, "image/svg+xml", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes())
                .with(actor(author)).with(csrf()))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("IMAGE_UNSUPPORTED_TYPE"));
        mvc.perform(upload(id, "image/png", DealImageSanitizerTest.image("gif", 4, 4)).with(actor(author)).with(csrf()))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(upload(id, "image/png", new byte[0]).with(actor(author)).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMAGE_EMPTY"));
        mvc.perform(upload(id, "image/png", new byte[sanitizer.maxBytes() + 1])
                .with(actor(author)).with(csrf()))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
        assertThat(storedImages()).isZero();
    }

    @Test
    void hiddenPostImageIsOwnerOnlyAndDeletingThePostRemovesBytes() throws Exception {
        var id = createPost(author);
        mvc.perform(upload(id, "image/png", DealImageSanitizerTest.image("png", 8, 8)).with(actor(author)).with(csrf()))
                .andExpect(status().isOk());
        jdbc.update("UPDATE hardware_deal_posts SET status = 'HIDDEN' WHERE id = ?", id);
        mvc.perform(get(BASE + "/" + id + "/image").with(actor(other))).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/" + id + "/image").with(actor(author))).andExpect(status().isOk());
        mvc.perform(upload(id, "image/png", DealImageSanitizerTest.image("png", 8, 8)).with(actor(author)).with(csrf()))
                .andExpect(status().isNotFound());
        jdbc.update("UPDATE hardware_deal_posts SET status = 'VISIBLE' WHERE id = ?", id);
        mvc.perform(delete(BASE + "/" + id).param("postVersion", "0").with(actor(author)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(storedImages()).isZero();
    }
}
