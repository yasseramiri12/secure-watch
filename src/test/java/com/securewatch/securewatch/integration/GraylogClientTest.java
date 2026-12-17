package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.exception.GraylogException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraylogClientTest {

    private static final String TEST_TOKEN = "secret-graylog-72-token";
    private static final String TEST_STREAM_ID = "675f1a2b3c4d5e6f7a8b9c0d";

    private HttpServer mockServer;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        mockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + mockServer.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (mockServer != null) {
            mockServer.stop(0);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSendHttp11WithoutH2cUpgradeAndValidGraylog72JsonContract() {
        AtomicReference<String> authHeader = new AtomicReference<>();
        AtomicReference<String> xRequestedBy = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> upgradeHeader = new AtomicReference<>();
        AtomicReference<String> http2SettingsHeader = new AtomicReference<>();
        AtomicReference<String> protocol = new AtomicReference<>();
        AtomicReference<String> requestMethod = new AtomicReference<>();
        AtomicReference<String> requestPath = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();

        mockServer.createContext("/api/views/search/sync", exchange -> {
            authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            xRequestedBy.set(exchange.getRequestHeaders().getFirst("X-Requested-By"));
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            upgradeHeader.set(exchange.getRequestHeaders().getFirst("Upgrade"));
            http2SettingsHeader.set(exchange.getRequestHeaders().getFirst("HTTP2-Settings"));
            protocol.set(exchange.getProtocol());
            requestMethod.set(exchange.getRequestMethod());
            requestPath.set(exchange.getRequestURI().getPath());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            repondreJson(exchange, 200, construireReponseViews(List.of(), 0));
        });
        mockServer.start();

        GraylogConfiguration config = creerConfig(baseUrl, TEST_TOKEN, 25);
        GraylogClient client = new GraylogClient(config);

        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0, 123_456_789);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 15, 0, 987_654_321);
        GraylogSearchPage page = client.rechercherPageMessages(
                "sshd", TEST_STREAM_ID, debut, fin, 20, 10, false);

        String expectedBasic = "Basic " + Base64.getEncoder()
                .encodeToString((TEST_TOKEN + ":token").getBytes(StandardCharsets.UTF_8));
        assertEquals("POST", requestMethod.get());
        assertEquals("/api/views/search/sync", requestPath.get());
        assertEquals("HTTP/1.1", protocol.get());
        assertNull(upgradeHeader.get());
        assertNull(http2SettingsHeader.get());
        assertEquals(expectedBasic, authHeader.get());
        assertEquals("SecureWatch", xRequestedBy.get());
        assertEquals("application/json", contentType.get());
        assertTrue(page.messages().isEmpty());

        String rawBody = requestBody.get();
        assertFalse(rawBody.contains("\"stream_id\""));
        assertFalse(rawBody.contains("\"direction\""));
        assertFalse(rawBody.contains(TEST_TOKEN));

        Map<String, Object> parsed = GraylogJsonParser.parseObject(rawBody);
        List<Object> queries = (List<Object>) parsed.get("queries");
        assertEquals(1, queries.size());

        Map<String, Object> q0 = (Map<String, Object>) queries.get(0);
        assertEquals("sw-query", q0.get("id"));

        Map<String, Object> queryBlock = (Map<String, Object>) q0.get("query");
        assertEquals("elasticsearch", queryBlock.get("type"));
        assertEquals("sshd", queryBlock.get("query_string"));

        Map<String, Object> timerange = (Map<String, Object>) q0.get("timerange");
        assertEquals("absolute", timerange.get("type"));
        assertEquals("2026-12-16T19:00:00.123Z", timerange.get("from"));
        assertEquals("2026-12-16T19:15:00.987Z", timerange.get("to"));

        Map<String, Object> filter = (Map<String, Object>) q0.get("filter");
        assertEquals("or", filter.get("type"));
        List<Object> filters = (List<Object>) filter.get("filters");
        assertEquals(1, filters.size());
        Map<String, Object> streamFilter = (Map<String, Object>) filters.get(0);
        assertEquals("stream", streamFilter.get("type"));
        assertEquals(TEST_STREAM_ID, streamFilter.get("id"));

        List<Object> searchTypes = (List<Object>) q0.get("search_types");
        assertEquals(1, searchTypes.size());
        Map<String, Object> messageList = (Map<String, Object>) searchTypes.get(0);
        assertEquals("sw-messages", messageList.get("id"));
        assertEquals("messages", messageList.get("type"));
        assertEquals(10L, ((Number) messageList.get("limit")).longValue());
        assertEquals(20L, ((Number) messageList.get("offset")).longValue());

        List<Object> sortList = (List<Object>) messageList.get("sort");
        Map<String, Object> sort0 = (Map<String, Object>) sortList.get(0);
        assertEquals("timestamp", sort0.get("field"));
        assertEquals("DESC", sort0.get("order"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSafelyEscapeSpecialCharactersInQueryPayload() {
        String requeteSpeciale = "message:\"Failed password\" AND path:\\var\\log\\auth.log AND café\tOK\nline2";
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 10, 0);

        String json = GraylogClient.construirePayloadViewsSearch(
                requeteSpeciale, TEST_STREAM_ID, debut, fin, 5, 50, true);

        Map<String, Object> parsed = GraylogJsonParser.parseObject(json);
        List<Object> queries = (List<Object>) parsed.get("queries");
        Map<String, Object> q0 = (Map<String, Object>) queries.get(0);
        Map<String, Object> queryBlock = (Map<String, Object>) q0.get("query");
        assertEquals(requeteSpeciale, queryBlock.get("query_string"));

        List<Object> searchTypes = (List<Object>) q0.get("search_types");
        Map<String, Object> st0 = (Map<String, Object>) searchTypes.get(0);
        List<Object> sort = (List<Object>) st0.get("sort");
        Map<String, Object> sort0 = (Map<String, Object>) sort.get(0);
        assertEquals("ASC", sort0.get("order"));
    }

    @Test
    void shouldOmitStreamFilterBlockWhenStreamIdIsNotProvided() {
        AtomicReference<String> requestBody = new AtomicReference<>();
        mockServer.createContext("/api/views/search/sync", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            repondreJson(exchange, 200, construireReponseViews(List.of(), 0));
        });
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 10));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        client.rechercherPageMessages("*", null, debut, fin, 0, 10, true);
        assertFalse(requestBody.get().contains("\"filter\""));
        assertTrue(requestBody.get().contains("\"order\":\"ASC\""));
    }

    @Test
    void shouldRetrieveAndMapUbuntuSshAndSudoSecurityMessages() {
        String msg1 = """
                {
                  "index": "graylog_42",
                  "message": {
                    "_id": "msg-ssh-001",
                    "timestamp": "2026-12-16T19:05:10.250Z",
                    "source": "ubuntu-sec-vm",
                    "message": "sshd[4120]: Failed password for invalid user admin from 203.0.113.55 port 49812 ssh2",
                    "facility": "auth",
                    "level": 4,
                    "gl2_source_input": "ubuntu-syslog-5140"
                  }
                }""";
        String msg2 = """
                {
                  "index": "graylog_42",
                  "message": {
                    "_id": "msg-sudo-002",
                    "timestamp": "2026-12-16T19:06:00.000Z",
                    "source": "ubuntu-sec-vm",
                    "message": "sudo: yasser : TTY=pts/0 ; PWD=/home/yasser ; USER=root ; COMMAND=/usr/bin/cat /etc/shadow",
                    "facility": "authpriv",
                    "level": 2
                  }
                }""";

        mockServer.createContext("/api/views/search/sync", exchange ->
                repondreJson(exchange, 200, construireReponseViews(List.of(msg1, msg2), 2)));
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 50));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 15, 0);

        GraylogSearchPage page = client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 50, true);
        assertEquals(2, page.totalResults());
        assertEquals(2, page.messages().size());
        assertEquals(0, page.offset());
        assertEquals(50, page.limit());

        GraylogMessageDto sshDto = page.messages().get(0);
        assertEquals("msg-ssh-001", sshDto.idGraylog());
        assertEquals("ubuntu-sec-vm", sshDto.source());
        assertEquals("203.0.113.55", sshDto.sourceIp());
        assertEquals("admin", sshDto.username());
        assertEquals("auth", sshDto.facility());
        assertEquals(NiveauLog.AVERTISSEMENT, sshDto.severity());
        assertEquals("ubuntu-syslog-5140", sshDto.additionalFields().get("gl2_source_input"));
        assertTrue(sshDto.versLog().contient("203.0.113.55"));

        GraylogMessageDto sudoDto = page.messages().get(1);
        assertEquals("msg-sudo-002", sudoDto.idGraylog());
        assertEquals("yasser", sudoDto.username());
        assertEquals(NiveauLog.CRITIQUE, sudoDto.severity());
    }

    @Test
    void shouldIncludeEndpointStatusAndErrorBodyOnHttp400WithoutLeakingSecrets() {
        String graylog400Body = "{\"type\":\"ApiError\",\"message\":\"Unrecognized field validation failure ("
                + TEST_TOKEN + ")\"}";
        mockServer.createContext("/api/views/search/sync", exchange ->
                repondreJson(exchange, 400, graylog400Body));
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 10));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        GraylogException ex = assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, false));

        assertTrue(ex.getMessage().contains("400"));
        assertTrue(ex.getMessage().contains("/api/views/search/sync"));
        assertTrue(ex.getMessage().contains("Unrecognized field validation failure"));
        assertFalse(ex.getMessage().contains(TEST_TOKEN));
    }

    @Test
    void shouldHandleHttp401And403AuthenticationErrorsWithoutLeakingSecret() {
        AtomicInteger call = new AtomicInteger(0);
        mockServer.createContext("/api/views/search/sync", exchange -> {
            int status = call.getAndIncrement() == 0 ? 401 : 403;
            repondreJson(exchange, status, "{\"type\":\"ApiError\",\"message\":\"Access denied\"}");
        });
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 10));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        GraylogException ex401 = assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
        assertNotNull(ex401.getMessage());
        assertTrue(ex401.getMessage().contains("401"));
        assertTrue(ex401.getMessage().contains("/api/views/search/sync"));
        assertTrue(ex401.getMessage().contains("Access denied"));
        assertFalse(ex401.getMessage().contains(TEST_TOKEN));

        GraylogException ex403 = assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
        assertTrue(ex403.getMessage().contains("403"));
        assertTrue(ex403.getMessage().contains("/api/views/search/sync"));
        assertFalse(ex403.getMessage().contains(TEST_TOKEN));
    }

    @Test
    void shouldFailCleanlyWhenGraylogIsUnavailableOrTimesOut() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        String unreachableUrl = "http://127.0.0.1:" + closedPort;

        GraylogConfiguration unreachableConfig = new GraylogConfiguration(
                unreachableUrl, TEST_TOKEN, TEST_STREAM_ID,
                10, 60, 500, 500, 5, false);
        GraylogClient unreachableClient = new GraylogClient(unreachableConfig);

        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        assertThrows(GraylogException.class, () ->
                unreachableClient.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));

        mockServer.createContext("/api/views/search/sync", exchange -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            repondreJson(exchange, 200, construireReponseViews(List.of(), 0));
        });
        mockServer.start();

        GraylogConfiguration timeoutConfig = new GraylogConfiguration(
                baseUrl, TEST_TOKEN, TEST_STREAM_ID,
                10, 60, 1_000, 150, 5, false);
        GraylogClient timeoutClient = new GraylogClient(timeoutConfig);

        GraylogException timeoutEx = assertThrows(GraylogException.class, () ->
                timeoutClient.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
        assertTrue(timeoutEx.getMessage().toLowerCase().contains("délai"));
    }

    @Test
    void shouldHandleRequestInterruptionAndPreserveInterruptFlag() throws InterruptedException {
        CountDownLatch requestReachedServer = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        mockServer.createContext("/api/views/search/sync", exchange -> {
            requestReachedServer.countDown();
            try {
                releaseServer.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            repondreJson(exchange, 200, construireReponseViews(List.of(), 0));
        });
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 10));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        AtomicBoolean interruptedFlagPreserved = new AtomicBoolean(false);
        AtomicReference<Throwable> thrown = new AtomicReference<>();

        Thread worker = new Thread(() -> {
            try {
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true);
            } catch (Throwable t) {
                thrown.set(t);
                interruptedFlagPreserved.set(Thread.currentThread().isInterrupted());
            }
        });
        worker.start();
        assertTrue(requestReachedServer.await(2, TimeUnit.SECONDS));
        worker.interrupt();
        worker.join(3_000);
        releaseServer.countDown();

        assertTrue(thrown.get() instanceof GraylogException);
        assertTrue(thrown.get().getMessage().toLowerCase().contains("interrompue"));
        assertTrue(interruptedFlagPreserved.get());
    }

    @Test
    void shouldRejectMalformedGraylogResponses() {
        AtomicInteger call = new AtomicInteger(0);
        mockServer.createContext("/api/views/search/sync", exchange -> {
            int n = call.getAndIncrement();
            if (n == 0) {
                repondreJson(exchange, 200, "{corrupted-json");
            } else if (n == 1) {
                repondreJson(exchange, 200, "{\"unexpected_key\": 123}");
            } else {
                repondreJson(exchange, 200,
                        "{\"results\":{\"sw-query\":{\"errors\":[{\"description\":\"Parse error\"}]}}}");
            }
        });
        mockServer.start();

        GraylogClient client = new GraylogClient(creerConfig(baseUrl, TEST_TOKEN, 10));
        LocalDateTime debut = LocalDateTime.of(2026, 12, 16, 19, 0, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 16, 19, 5, 0);

        assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
        assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
        assertThrows(GraylogException.class, () ->
                client.rechercherPageMessages("*", TEST_STREAM_ID, debut, fin, 0, 10, true));
    }

    private static GraylogConfiguration creerConfig(String url, String token, int pageSize) {
        return new GraylogConfiguration(url, token, TEST_STREAM_ID, pageSize, 60, 3_000, 5_000, 5, false);
    }

    static String construireReponseViews(List<String> objetsMessagesJson, long totalResults) {
        return """
                {
                  "results": {
                    "sw-query": {
                      "search_types": {
                        "sw-messages": {
                          "type": "messages",
                          "messages": [%s],
                          "total_results": %d
                        }
                      }
                    }
                  }
                }""".formatted(String.join(",", objetsMessagesJson), totalResults);
    }

    static void repondreJson(HttpExchange exchange, int statut, String corps) throws IOException {
        byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(statut, octets.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(octets);
        }
    }
}
