package com.ltz.performance.api.controller;

import com.ltz.performance.application.service.PerformanceAccountErasureService;
import com.ltz.performance.infrastructure.client.PerformancePeerDoubles;
import com.ltz.performance.infrastructure.persistence.PostgresIntegrationSupport;
import com.ltz.performance.infrastructure.security.PerformanceTestAuth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PERF-22: oyuncu deneyimi paylaşımı ve keşfi. Gerçek Auth issuer/JWKS, Performance HTTP güvenliği ve geçici
 * PostgreSQL; Game ve Hardware YEREL SAPMADIR ({@link PerformancePeerDoubles}), gerçek entegrasyon DEĞİLDİR.
 */
@SpringBootTest(properties = {"logging.level.root=INFO", "debug=false"})
@AutoConfigureMockMvc
class PerformanceExperienceIntegrationTest extends PostgresIntegrationSupport {
    static final String EXPERIENCES = "/api/v1/performance/experiences";
    static final String SESSIONS = "/api/v1/performance/sessions";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PerformanceAccountErasureService erasure;

    @AfterEach
    void resetPeers() { PerformancePeerDoubles.resetBehaviour(); }

    // ---------- yardımcılar ----------

    record Rig(UUID account, UUID profile, UUID cpu, UUID gpu) { }

    static String bearer(UUID account) throws Exception { return "Bearer " + PerformanceTestAuth.AUTH.token(account, "PLAYER"); }

    static UUID game(String title) {
        UUID id = UUID.randomUUID();
        PerformancePeerDoubles.registerGame(id, title);
        return id;
    }

    static String components(UUID cpu, String cpuName, UUID gpu, String gpuName, int ramEach) {
        return "[{\"category\":\"CPU\",\"productId\":\"" + cpu + "\",\"modelName\":\"" + cpuName + "\",\"quantity\":1},"
                + "{\"category\":\"GPU\",\"productId\":\"" + gpu + "\",\"modelName\":\"" + gpuName + "\",\"quantity\":1},"
                + "{\"category\":\"RAM\",\"productId\":null,\"modelName\":\"DDR4\",\"quantity\":2,"
                + "\"specifications\":{\"capacityGb\":" + ramEach + "}},"
                + "{\"category\":\"STORAGE\",\"modelName\":\"Gizli SSD\",\"quantity\":1,\"serialNumber\":\"SN-GIZLI\"}]";
    }

    /** Hesap + kayıtlı bilgisayar (varsayılan: Ryzen 5 5600, RTX 3060, 2x8 GB). */
    static Rig rig(UUID cpu, UUID gpu) {
        UUID account = UUID.randomUUID();
        UUID profile = UUID.randomUUID();
        PerformancePeerDoubles.registerProfile(account, profile);
        PerformancePeerDoubles.registerComponents(account, profile, components(cpu, "Ryzen 5 5600", gpu, "RTX 3060", 8));
        return new Rig(account, profile, cpu, gpu);
    }

    static String publishBody(UUID request, UUID game, UUID profile, String fps, boolean consent) {
        return "{\"clientRequestId\":\"" + request + "\",\"gameId\":\"" + game + "\",\"hardwareProfileId\":\"" + profile
                + "\",\"resolution\":\"1920x1080\",\"graphicsPreset\":\"HIGH\",\"avgFps\":" + fps
                + ",\"note\":\"Kalabalık sahnelerde 50 FPS'ye düştü\",\"consent\":" + consent + "}";
    }

    JsonNode publish(Rig rig, UUID game, int expectedStatus) throws Exception {
        var result = mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), game, rig.profile(), "75", true)))
                .andExpect(status().is(expectedStatus)).andReturn();
        return json.readTree(result.getResponse().getContentAsString());
    }

    JsonNode discover(UUID viewer, String query) throws Exception {
        var result = mvc.perform(get(EXPERIENCES + "?" + query).header("Authorization", bearer(viewer)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store, private")).andReturn();
        return json.readTree(result.getResponse().getContentAsString());
    }

    int count(UUID account) {
        return jdbc.queryForObject("SELECT count(*) FROM performance_experiences WHERE user_id=?", Integer.class, account);
    }

    // ---------- kimlik doğrulama ----------

    @Test
    void anonymousCallsAreRejected() throws Exception {
        UUID id = UUID.randomUUID();
        for (var request : List.of(get(EXPERIENCES + "?gameId=" + id), get(EXPERIENCES + "/mine"),
                get(EXPERIENCES + "/preview?hardwareProfileId=" + id),
                post(EXPERIENCES).contentType(MediaType.APPLICATION_JSON).content("{}"),
                put(EXPERIENCES + "/" + id).contentType(MediaType.APPLICATION_JSON).content("{}"),
                post(EXPERIENCES + "/" + id + "/unpublish"), delete(EXPERIENCES + "/" + id))) {
            mvc.perform(request).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        }
    }

    // ---------- önizleme ----------

    @Test
    void previewShowsOnlyTheHardwareSummaryAndRejectsForeignProfiles() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        var body = json.readTree(mvc.perform(get(EXPERIENCES + "/preview?hardwareProfileId=" + rig.profile())
                .header("Authorization", bearer(rig.account()))).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString());
        assertThat(body.get("publishable").asBoolean()).isTrue();
        assertThat(body.get("hardware").get("cpuName").asString()).isEqualTo("Ryzen 5 5600");
        assertThat(body.get("hardware").get("gpuName").asString()).isEqualTo("RTX 3060");
        assertThat(body.get("hardware").get("ramGb").asInt()).isEqualTo(16);
        assertThat(body.toString()).doesNotContain("Gizli SSD").doesNotContain("SN-GIZLI")
                .doesNotContain(rig.profile().toString()).doesNotContain(rig.cpu().toString());
        mvc.perform(get(EXPERIENCES + "/preview?hardwareProfileId=" + rig.profile())
                .header("Authorization", bearer(UUID.randomUUID()))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("HARDWARE_PROFILE_NOT_FOUND"));
        assertThat(PerformancePeerDoubles.lastHardwareAuthorization()).startsWith("Bearer ");
    }

    // ---------- yayın ----------

    @Test
    void publishRequiresExplicitConsentAndStoresNothingWithout() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Cyberpunk 2077");
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), game, rig.profile(), "75", false)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("EXPERIENCE_CONSENT_REQUIRED"));
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), game, rig.profile(), "75", true).replace(",\"consent\":true", "")))
                .andExpect(status().isBadRequest());
        assertThat(count(rig.account())).isZero();
        assertThat(PerformancePeerDoubles.hardwareCalls()).isZero();
    }

    @Test
    void publishValidatesInputAndOwnership() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Elden Ring");
        for (String fps : List.of("0", "-5", "1001", "null", "\"abc\"")) {
            mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(publishBody(UUID.randomUUID(), game, rig.profile(), fps, true)))
                    .andExpect(status().isBadRequest());
        }
        String mass = publishBody(UUID.randomUUID(), game, rig.profile(), "60", true)
                .replace("{", "{\"userId\":\"" + UUID.randomUUID() + "\",");
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON).content(mass)).andExpect(status().isBadRequest());
        // Başkasının bilgisayarı ve olmayan oyun reddedilir.
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(UUID.randomUUID()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), game, rig.profile(), "60", true)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("HARDWARE_PROFILE_NOT_FOUND"));
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), UUID.randomUUID(), rig.profile(), "60", true)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("GAME_NOT_FOUND"));
        assertThat(count(rig.account())).isZero();
    }

    @Test
    void emptyHardwareSummaryCannotBePublished() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        PerformancePeerDoubles.registerComponents(rig.account(), rig.profile(),
                "[{\"category\":\"STORAGE\",\"modelName\":\"SSD\",\"quantity\":1}]");
        mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(UUID.randomUUID(), game("Oyun"), rig.profile(), "60", true)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("HARDWARE_SUMMARY_EMPTY"));
        assertThat(count(rig.account())).isZero();
    }

    @Test
    void publishDoesNotEndActiveSessionOrPublishPrivateRecords() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Baldur's Gate 3");
        String auth = bearer(rig.account());
        mvc.perform(post(SESSIONS).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"gameId\":\"" + game + "\"}")).andExpect(status().isCreated());
        publish(rig, game, 201);
        // Aktif oturum olduğu gibi kalır; paylaşılan listede yalnız yayımlanan deneyim vardır.
        mvc.perform(get(SESSIONS + "/active").header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        var page = discover(UUID.randomUUID(), "gameId=" + game);
        assertThat(page.get("items").size()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM performance_experiences", Integer.class)).isNotNull();
    }

    @Test
    void sharedCardsExposeAuthorButNoDeviceOrProfileIdentifiers() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Hogwarts Legacy");
        var created = publish(rig, game, 201);
        assertThat(created.get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(created.get("version").asLong()).isZero();
        var viewer = UUID.randomUUID();
        var card = discover(viewer, "gameId=" + game).get("items").get(0);
        List<String> names = new ArrayList<>();
        card.propertyNames().forEach(names::add);
        assertThat(names).containsExactlyInAnyOrder("id", "authorId", "gameId", "gameTitle", "hardware", "resolution",
                "graphicsPreset", "avgFps", "note", "publishedAt", "matchReasons", "mine");
        // Yazar kimliği yalnız authorId alanındadır; bilgisayar profili ve katalog ürün kimlikleri hiç dönmez.
        assertThat(card.get("authorId").asString()).isEqualTo(rig.account().toString());
        assertThat(card.toString()).doesNotContain(rig.profile().toString())
                .doesNotContain(rig.cpu().toString()).doesNotContain(rig.gpu().toString()).doesNotContain("Gizli SSD")
                .doesNotContain("SN-GIZLI");
        assertThat(card.get("hardware").get("gpuName").asString()).isEqualTo("RTX 3060");
        assertThat(card.get("avgFps").asDouble()).isEqualTo(75.0);
        assertThat(card.get("matchReasons").size()).isZero();
        assertThat(card.get("mine").asBoolean()).isFalse();
        // Engel kararı izleyiciye göre verilsin diye User'a izleyicinin kendi Bearer'ı iletilir.
        assertThat(PerformancePeerDoubles.lastUserViewer()).isEqualTo(viewer);
    }

    @Test
    void authorWhoseUserCardIsWithheldHasNoIdentifierInTheResponse() throws Exception {
        var hidden = rig(UUID.randomUUID(), UUID.randomUUID());
        var shown = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Elden Ring");
        publish(hidden, game, 201);
        publish(shown, game, 201);
        // User toplu kartı engelli, yasaklı veya silinmiş hesabı izleyiciye döndürmez.
        PerformancePeerDoubles.hideUser(hidden.account());
        var body = mvc.perform(get(EXPERIENCES + "?gameId=" + game).header("Authorization", bearer(UUID.randomUUID())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(hidden.account().toString()).contains(shown.account().toString());
        var items = json.readTree(body).get("items");
        assertThat(items.size()).isEqualTo(2);
        int withheld = 0;
        for (JsonNode item : items) {
            if (item.get("authorId").isNull()) withheld++;
        }
        assertThat(withheld).isEqualTo(1);
    }

    @Test
    void unreachableUserHidesOtherAuthorsButKeepsTheViewersOwnIdentifier() throws Exception {
        var viewer = rig(UUID.randomUUID(), UUID.randomUUID());
        var other = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Stardew Valley");
        publish(viewer, game, 201);
        publish(other, game, 201);
        PerformancePeerDoubles.forceUser(503, null);
        var body = mvc.perform(get(EXPERIENCES + "?gameId=" + game).header("Authorization", bearer(viewer.account())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(other.account().toString());
        for (JsonNode item : json.readTree(body).get("items")) {
            if (item.get("mine").asBoolean()) {
                assertThat(item.get("authorId").asString()).isEqualTo(viewer.account().toString());
            } else {
                assertThat(item.get("authorId").isNull()).isTrue();
            }
        }
    }

    @Test
    void retryWithSameRequestIdDoesNotDuplicateAndPartialFailureLeavesNothing() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Starfield");
        UUID request = UUID.randomUUID();
        String body = publishBody(request, game, rig.profile(), "58.5", true);
        String auth = bearer(rig.account());
        // Hardware kesintisi: 503 ve kayıt yok.
        PerformancePeerDoubles.forceHardware(503, null, 0);
        mvc.perform(post(EXPERIENCES).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable());
        assertThat(count(rig.account())).isZero();
        PerformancePeerDoubles.resetBehaviour();
        var first = json.readTree(mvc.perform(post(EXPERIENCES).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString());
        var second = json.readTree(mvc.perform(post(EXPERIENCES).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());
        assertThat(second.get("id").asString()).isEqualTo(first.get("id").asString());
        assertThat(count(rig.account())).isEqualTo(1);
        // Aynı kimlik farklı içerikle yeniden kullanılamaz.
        mvc.perform(post(EXPERIENCES).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(publishBody(request, game, rig.profile(), "99", true))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        assertThat(count(rig.account())).isEqualTo(1);
    }

    @Test
    void snapshotStaysFrozenAfterHardwareUpgrade() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Alan Wake 2");
        var created = publish(rig, game, 201);
        PerformancePeerDoubles.registerComponents(rig.account(), rig.profile(),
                components(UUID.randomUUID(), "Ryzen 7 7800X3D", UUID.randomUUID(), "RTX 4080", 16));
        var preview = json.readTree(mvc.perform(get(EXPERIENCES + "/preview?hardwareProfileId=" + rig.profile())
                .header("Authorization", bearer(rig.account()))).andReturn().getResponse().getContentAsString());
        assertThat(preview.get("hardware").get("gpuName").asString()).isEqualTo("RTX 4080");
        var card = discover(UUID.randomUUID(), "gameId=" + game).get("items").get(0);
        assertThat(card.get("id").asString()).isEqualTo(created.get("id").asString());
        assertThat(card.get("hardware").get("gpuName").asString()).isEqualTo("RTX 3060");
        assertThat(card.get("hardware").get("ramGb").asInt()).isEqualTo(16);
    }

    // ---------- keşif ----------

    @Test
    void discoveryPrioritizesSimilarSystemsAndExplainsWhy() throws Exception {
        UUID cpu = UUID.randomUUID();
        UUID gpu = UUID.randomUUID();
        UUID game = game("Forza Horizon 5");
        var both = rig(cpu, gpu);
        var gpuOnly = rig(UUID.randomUUID(), gpu);
        var cpuOnly = rig(cpu, UUID.randomUUID());
        var none = rig(UUID.randomUUID(), UUID.randomUUID());
        publish(none, game, 201);
        publish(cpuOnly, game, 201);
        publish(gpuOnly, game, 201);
        publish(both, game, 201);
        var viewer = rig(cpu, gpu);
        var items = discover(viewer.account(), "gameId=" + game + "&hardwareProfileId=" + viewer.profile()).get("items");
        assertThat(items.size()).isEqualTo(4);
        assertThat(reasons(items.get(0))).containsExactly("SAME_GPU", "SAME_CPU", "SAME_RAM");
        assertThat(reasons(items.get(1))).containsExactly("SAME_GPU", "SAME_RAM");
        assertThat(reasons(items.get(2))).containsExactly("SAME_CPU", "SAME_RAM");
        assertThat(reasons(items.get(3))).containsExactly("SAME_RAM");
        // Bilgisayar seçilmezse hiçbir eşleşme iddia edilmez.
        for (JsonNode item : discover(viewer.account(), "gameId=" + game).get("items")) {
            assertThat(item.get("matchReasons").size()).isZero();
        }
        // Başka oyunun deneyimleri karışmaz.
        assertThat(discover(viewer.account(), "gameId=" + game("Başka Oyun")).get("items").size()).isZero();
    }

    private static List<String> reasons(JsonNode item) {
        List<String> values = new ArrayList<>();
        item.get("matchReasons").forEach(n -> values.add(n.asString()));
        return values;
    }

    @Test
    void discoveryFiltersByResolutionAndPresetAndPaginates() throws Exception {
        UUID game = game("Hades II");
        var viewer = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            var rig = rig(UUID.randomUUID(), UUID.randomUUID());
            String body = publishBody(UUID.randomUUID(), game, rig.profile(), "70", true);
            if (i == 2) body = body.replace("1920x1080", "2560x1440").replace("HIGH", "ULTRA");
            mvc.perform(post(EXPERIENCES).header("Authorization", bearer(rig.account()))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        }
        assertThat(discover(viewer, "gameId=" + game + "&resolution=2560x1440").get("items").size()).isEqualTo(1);
        assertThat(discover(viewer, "gameId=" + game + "&graphicsPreset=HIGH").get("items").size()).isEqualTo(2);
        assertThat(discover(viewer, "gameId=" + game + "&resolution=2560x1440&graphicsPreset=HIGH").get("items").size())
                .isZero();
        var first = discover(viewer, "gameId=" + game + "&size=2");
        assertThat(first.get("hasNext").asBoolean()).isTrue();
        assertThat(first.get("totalElements").asLong()).isEqualTo(3);
        var second = discover(viewer, "gameId=" + game + "&size=2&page=1");
        assertThat(second.get("items").size()).isEqualTo(1);
        assertThat(second.get("hasNext").asBoolean()).isFalse();
        for (String bad : List.of("gameId=" + game + "&size=0", "gameId=" + game + "&size=51",
                "gameId=" + game + "&page=-1", "gameId=" + game + "&resolution=abc", "gameId=yok", "similarOnly=true")) {
            mvc.perform(get(EXPERIENCES + "?" + bad).header("Authorization", bearer(viewer)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void feedWithoutGameListsAllGamesAndSimilarOnlyNarrowsToMatchingSystems() throws Exception {
        UUID cpu = UUID.randomUUID();
        UUID gpu = UUID.randomUUID();
        UUID gameA = game("Feed Oyunu A");
        UUID gameB = game("Feed Oyunu B");
        publish(rig(cpu, gpu), gameA, 201);
        publish(rig(UUID.randomUUID(), UUID.randomUUID()), gameB, 201);
        var viewer = rig(UUID.randomUUID(), UUID.randomUUID());
        var all = discover(viewer.account(), "size=50");
        assertThat(all.get("totalElements").asLong()).isGreaterThanOrEqualTo(2);
        var titles = new ArrayList<String>();
        all.get("items").forEach(n -> titles.add(n.get("gameTitle").asString()));
        assertThat(titles).contains("Feed Oyunu A", "Feed Oyunu B");

        var mine = rig(cpu, gpu);
        var similar = discover(mine.account(), "similarOnly=true&hardwareProfileId=" + mine.profile() + "&size=50");
        assertThat(similar.get("items").size()).isGreaterThanOrEqualTo(1);
        for (JsonNode item : similar.get("items")) {
            assertThat(item.get("matchReasons").size()).isGreaterThan(0);
        }
        var similarTitles = new ArrayList<String>();
        similar.get("items").forEach(n -> similarTitles.add(n.get("gameTitle").asString()));
        assertThat(similarTitles).contains("Feed Oyunu A");
    }

    @Test
    void similarityRequiresAnOwnedProfile() throws Exception {
        UUID game = game("Portal 2");
        mvc.perform(get(EXPERIENCES + "?gameId=" + game + "&hardwareProfileId=" + UUID.randomUUID())
                .header("Authorization", bearer(UUID.randomUUID()))).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("HARDWARE_PROFILE_NOT_FOUND"));
    }

    // ---------- sahip işlemleri ----------

    @Test
    void ownerCanEditUnpublishRepublishAndDeleteWhileOthersCannot() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Doom Eternal");
        String auth = bearer(rig.account());
        String stranger = bearer(UUID.randomUUID());
        String id = publish(rig, game, 201).get("id").asString();
        String edit = "{\"resolution\":\"2560x1440\",\"graphicsPreset\":\"ULTRA\",\"avgFps\":101.5,\"note\":\"  \"}";
        // Yabancı hesap düzenleyemez, kaldıramaz, silemez; hepsi 404.
        mvc.perform(put(EXPERIENCES + "/" + id).header("Authorization", stranger)
                .contentType(MediaType.APPLICATION_JSON).content(edit)).andExpect(status().isNotFound());
        mvc.perform(post(EXPERIENCES + "/" + id + "/unpublish").header("Authorization", stranger))
                .andExpect(status().isNotFound());
        mvc.perform(delete(EXPERIENCES + "/" + id).header("Authorization", stranger)).andExpect(status().isNotFound());
        mvc.perform(put(EXPERIENCES + "/" + id).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(edit)).andExpect(status().isOk()).andExpect(jsonPath("$.avgFps").value(101.5))
                .andExpect(jsonPath("$.graphicsPreset").value("ULTRA")).andExpect(jsonPath("$.note").doesNotExist())
                .andExpect(jsonPath("$.hardware.gpuName").value("RTX 3060"));
        mvc.perform(put(EXPERIENCES + "/" + id).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content(edit.replace("101.5", "0"))).andExpect(status().isBadRequest());
        var viewer = UUID.randomUUID();
        assertThat(discover(viewer, "gameId=" + game).get("items").get(0).get("avgFps").asDouble()).isEqualTo(101.5);
        // Yayından kaldırma keşiften hemen çıkarır, sahibinin listesinde kalır, tekrarı idempotenttir.
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(EXPERIENCES + "/" + id + "/unpublish").header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNPUBLISHED"))
                    .andExpect(jsonPath("$.publishedAt").doesNotExist());
        }
        assertThat(discover(viewer, "gameId=" + game).get("items").size()).isZero();
        var mine = json.readTree(mvc.perform(get(EXPERIENCES + "/mine").header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("status").asString()).isEqualTo("UNPUBLISHED");
        assertThat(mine.get(0).has("userId")).isFalse();
        // Tekrar yayın açık onay ister.
        mvc.perform(post(EXPERIENCES + "/" + id + "/publish").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"consent\":false}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("EXPERIENCE_CONSENT_REQUIRED"));
        assertThat(discover(viewer, "gameId=" + game).get("items").size()).isZero();
        mvc.perform(post(EXPERIENCES + "/" + id + "/publish").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"consent\":true}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        assertThat(discover(viewer, "gameId=" + game).get("items").size()).isEqualTo(1);
    }

    @Test
    void ownerDeleteIsPermanentAndRepeatedDeleteIsNotFound() throws Exception {
        var rig = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Hades");
        String auth = bearer(rig.account());
        String id = publish(rig, game, 201).get("id").asString();
        // Silme kalıcıdır; tekrarı 404.
        mvc.perform(delete(EXPERIENCES + "/" + id).header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(delete(EXPERIENCES + "/" + id).header("Authorization", auth)).andExpect(status().isNotFound());
        assertThat(discover(UUID.randomUUID(), "gameId=" + game).get("items").size()).isZero();
        assertThat(count(rig.account())).isZero();
    }

    @Test
    void mineListsOnlyTheCallersExperiences() throws Exception {
        var a = rig(UUID.randomUUID(), UUID.randomUUID());
        var b = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Celeste");
        publish(a, game, 201);
        publish(b, game, 201);
        var mine = json.readTree(mvc.perform(get(EXPERIENCES + "/mine").header("Authorization", bearer(a.account())))
                .andReturn().getResponse().getContentAsString());
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("hardwareProfileId").asString()).isEqualTo(a.profile().toString());
    }

    @Test
    void accountErasureRemovesSharedExperiences() throws Exception {
        var target = rig(UUID.randomUUID(), UUID.randomUUID());
        var bystander = rig(UUID.randomUUID(), UUID.randomUUID());
        UUID game = game("Hollow Knight");
        publish(target, game, 201);
        publish(bystander, game, 201);
        assertThat(erasure.erase(target.account())).isTrue();
        assertThat(count(target.account())).isZero();
        assertThat(count(bystander.account())).isEqualTo(1);
    }
}
