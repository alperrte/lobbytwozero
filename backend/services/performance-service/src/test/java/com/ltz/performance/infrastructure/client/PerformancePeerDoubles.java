package com.ltz.performance.infrastructure.client;

import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Game (GAME-15), Hardware (HW-17) ve User (toplu profil kartı) servislerinin YEREL SAPMALARI: docs/api.md'deki sözleşme biçimini taklit eden
 * mock sunucudur. Gerçek Game/Hardware entegrasyonu DEĞİLDİR; yalnız Performance istemcilerinin sözleşme
 * davranışını (200/404/hata/bozuk gövde/zaman aşımı) sınamak içindir.
 */
public final class PerformancePeerDoubles {
    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final HttpServer SERVER;
    private static final Map<UUID, String> GAMES = new ConcurrentHashMap<>();
    private static final Map<String, Long> PROFILES = new ConcurrentHashMap<>();
    private static final Map<String, String> COMPONENTS = new ConcurrentHashMap<>();
    private static final AtomicInteger GAME_CALLS = new AtomicInteger();
    private static final AtomicInteger HARDWARE_CALLS = new AtomicInteger();
    private static final AtomicReference<String> LAST_HARDWARE_AUTHORIZATION = new AtomicReference<>();
    /** User'ın izleyiciye kart döndürmediği hesaplar (olmayan, yasaklı, engelli yerine geçer). */
    private static final Set<UUID> HIDDEN_USERS = ConcurrentHashMap.newKeySet();
    private static final AtomicInteger USER_CALLS = new AtomicInteger();
    private static final AtomicReference<String> LAST_USER_AUTHORIZATION = new AtomicReference<>();
    private static volatile int userStatus = 200;
    private static volatile String userBody;
    private static volatile int gameStatus = 200;
    private static volatile String gameBody;
    private static volatile int hardwareStatus = 200;
    private static volatile String hardwareBody;
    private static volatile long hardwareDelayMillis;

    static {
        try {
            SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            SERVER.createContext("/api/v1/game/games/batch", PerformancePeerDoubles::games);
            SERVER.createContext("/api/v1/hardware/profiles/batch", PerformancePeerDoubles::hardware);
            SERVER.createContext("/api/v1/user/profiles/batch", PerformancePeerDoubles::users);
            // Gecikmeli bir Hardware yanıtı sonraki testlerin Game çağrısını bekletmesin.
            SERVER.setExecutor(Executors.newCachedThreadPool(runnable -> {
                Thread thread = new Thread(runnable, "peer-double");
                thread.setDaemon(true);
                return thread;
            }));
            SERVER.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> SERVER.stop(0)));
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private PerformancePeerDoubles() { }

    public static String origin() { return "http://127.0.0.1:" + SERVER.getAddress().getPort(); }

    public static void registerGame(UUID gameId, String title) { GAMES.put(gameId, title); }

    public static void registerProfile(UUID account, UUID profileId) { registerProfile(account, profileId, 1L); }

    /** Hardware HW-17 yanıtındaki profileVersion değerini taklit eder; sürüm değişimi aynı kimlikle yeniden kayıtla simüle edilir. */
    public static void registerProfile(UUID account, UUID profileId, long version) { PROFILES.put(account + ":" + profileId, version); }

    /** HW-17 {@code components} dizisini (JSON metni) profile bağlar; sonraki donanım değişimi aynı çağrıyla simüle edilir. */
    public static void registerComponents(UUID account, UUID profileId, String componentsJson) {
        COMPONENTS.put(account + ":" + profileId, componentsJson);
    }

    public static void forceGame(int status, String body) {
        gameStatus = status;
        gameBody = body;
    }

    public static void forceHardware(int status, String body, long delayMillis) {
        hardwareStatus = status;
        hardwareBody = body;
        hardwareDelayMillis = delayMillis;
    }

    /** User toplu kartı bu hesabı izleyiciye döndürmez (engel, yasak veya silinme). */
    public static void hideUser(UUID account) { HIDDEN_USERS.add(account); }

    public static void forceUser(int status, String body) {
        userStatus = status;
        userBody = body;
    }

    public static int userCalls() { return USER_CALLS.get(); }

    public static String lastUserAuthorization() { return LAST_USER_AUTHORIZATION.get(); }

    /** User'a son iletilen Bearer'ın sahibi (JWT subject); iletilmediyse null. */
    public static UUID lastUserViewer() { return account(LAST_USER_AUTHORIZATION.get()); }

    public static void resetBehaviour() {
        forceGame(200, null);
        forceHardware(200, null, 0);
        forceUser(200, null);
        HIDDEN_USERS.clear();
        USER_CALLS.set(0);
        LAST_USER_AUTHORIZATION.set(null);
        GAME_CALLS.set(0);
        HARDWARE_CALLS.set(0);
        LAST_HARDWARE_AUTHORIZATION.set(null);
    }

    public static int gameCalls() { return GAME_CALLS.get(); }

    public static int hardwareCalls() { return HARDWARE_CALLS.get(); }

    public static String lastHardwareAuthorization() { return LAST_HARDWARE_AUTHORIZATION.get(); }

    private static void games(HttpExchange exchange) throws IOException {
        try {
            GAME_CALLS.incrementAndGet();
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (gameStatus != 200) {
                send(exchange, gameStatus, null);
                return;
            }
            if (gameBody != null) {
                send(exchange, 200, gameBody);
                return;
            }
            var items = new StringBuilder();
            var unavailable = new StringBuilder();
            var matcher = UUID_TEXT.matcher(request);
            while (matcher.find()) {
                var id = UUID.fromString(matcher.group());
                var title = GAMES.get(id);
                if (title != null) {
                    if (!items.isEmpty()) items.append(',');
                    items.append("{\"gameId\":\"%s\",\"title\":\"%s\"}".formatted(id, title));
                } else {
                    if (!unavailable.isEmpty()) unavailable.append(',');
                    unavailable.append('"').append(id).append('"');
                }
            }
            send(exchange, 200, "{\"items\":[%s],\"unavailable\":[%s]}".formatted(items, unavailable));
        } finally {
            exchange.close();
        }
    }

    private static void hardware(HttpExchange exchange) throws IOException {
        try {
            HARDWARE_CALLS.incrementAndGet();
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            LAST_HARDWARE_AUTHORIZATION.set(authorization);
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            sleep(hardwareDelayMillis);
            if (hardwareStatus != 200) {
                send(exchange, hardwareStatus, null);
                return;
            }
            if (hardwareBody != null) {
                send(exchange, 200, hardwareBody);
                return;
            }
            var matcher = UUID_TEXT.matcher(request);
            UUID profile = matcher.find() ? UUID.fromString(matcher.group()) : null;
            UUID account = account(authorization);
            if (profile == null || account == null || !PROFILES.containsKey(account + ":" + profile)) {
                send(exchange, 404, null);
                return;
            }
            String components = COMPONENTS.get(account + ":" + profile);
            send(exchange, 200, "{\"profiles\":[{\"profileId\":\"%s\",\"profileVersion\":%d%s}]}".formatted(profile,
                    PROFILES.get(account + ":" + profile), components == null ? ""
                            : ",\"components\":" + components + ",\"page\":{\"number\":0,\"size\":100,\"hasNext\":false}"));
        } finally {
            exchange.close();
        }
    }

    private static void users(HttpExchange exchange) throws IOException {
        try {
            USER_CALLS.incrementAndGet();
            LAST_USER_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (userStatus != 200 || userBody != null) {
                send(exchange, userStatus, userBody);
                return;
            }
            var items = new StringBuilder();
            var matcher = UUID_TEXT.matcher(request);
            while (matcher.find()) {
                var id = UUID.fromString(matcher.group());
                if (HIDDEN_USERS.contains(id)) continue;
                if (!items.isEmpty()) items.append(',');
                items.append("{\"userId\":\"%s\",\"username\":null,\"displayName\":null,\"avatar\":null}".formatted(id));
            }
            send(exchange, 200, "{\"items\":[%s]}".formatted(items));
        } finally {
            exchange.close();
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        if (body == null) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private static UUID account(String header) {
        try {
            if (header == null || !header.startsWith("Bearer ")) return null;
            return UUID.fromString(SignedJWT.parse(header.substring(7)).getJWTClaimsSet().getSubject());
        } catch (Exception _) {
            return null;
        }
    }

    private static void sleep(long millis) {
        if (millis <= 0) return;
        try {
            // Gecikmeli yanıtı simüle eder; hiç sayılmayan sayaç yalnız zaman aşımına kadar bekler.
            new CountDownLatch(1).await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }
}
