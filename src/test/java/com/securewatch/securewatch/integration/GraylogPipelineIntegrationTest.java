package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import com.securewatch.securewatch.dto.ResultatAnalyseDto;
import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.entity.CollecteCheckpoint;
import com.securewatch.securewatch.entity.Incident;
import com.securewatch.securewatch.entity.RegleDetection;
import com.securewatch.securewatch.entity.Systeme;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.repository.AlerteRepository;
import com.securewatch.securewatch.repository.CollecteCheckpointRepository;
import com.securewatch.securewatch.repository.IncidentRepository;
import com.securewatch.securewatch.repository.RegleDetectionRepository;
import com.securewatch.securewatch.repository.SystemeRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import com.securewatch.securewatch.service.AlertService;
import com.securewatch.securewatch.service.DetectionEngine;
import com.securewatch.securewatch.service.IncidentService;
import com.securewatch.securewatch.service.LogAnalysisService;
import com.securewatch.securewatch.service.LogIntegrationService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraylogPipelineIntegrationTest {

    private static final String STREAM_ID = "ubuntu-security-stream";
    private static final String TOKEN = "test-token-72";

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
    void shouldPaginateAcrossAllPagesWithoutSkippingEvents() {
        List<String> tousLesMessages = List.of(
                creerMessageJson("m-1", "2026-12-16T19:00:01.000Z", "ubuntu-vm", "Failed password 1", 4),
                creerMessageJson("m-2", "2026-12-16T19:00:02.000Z", "ubuntu-vm", "Failed password 2", 4),
                creerMessageJson("m-3", "2026-12-16T19:00:03.000Z", "ubuntu-vm", "Failed password 3", 4),
                creerMessageJson("m-4", "2026-12-16T19:00:04.000Z", "ubuntu-vm", "Failed password 4", 4),
                creerMessageJson("m-5", "2026-12-16T19:00:05.000Z", "ubuntu-vm", "Failed password 5", 4)
        );
        AtomicInteger appelsHttp = new AtomicInteger(0);

        mockServer.createContext("/api/views/search/sync", exchange -> {
            appelsHttp.incrementAndGet();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> req = GraylogJsonParser.parseObject(body);
            int offset = extraireOffsetRequete(req);
            int limit = extraireLimitRequete(req);
            int finIndex = Math.min(offset + limit, tousLesMessages.size());
            List<String> sousListe = offset < tousLesMessages.size()
                    ? tousLesMessages.subList(offset, finIndex)
                    : List.of();
            GraylogClientTest.repondreJson(exchange, 200,
                    GraylogClientTest.construireReponseViews(sousListe, tousLesMessages.size()));
        });
        mockServer.start();

        GraylogConfiguration config = new GraylogConfiguration(
                baseUrl, TOKEN, STREAM_ID, 2, 60, 3_000, 5_000, 5, false);
        GraylogClient client = new GraylogClient(config);
        LogIntegrationService service = new LogIntegrationService(client, config);

        List<GraylogMessageDto> collectes = service.collecterMessagesPlage(
                LocalDateTime.of(2026, 12, 16, 19, 0, 0),
                LocalDateTime.of(2026, 12, 16, 19, 5, 0));

        assertEquals(3, appelsHttp.get());
        assertEquals(5, collectes.size());
        assertEquals(List.of("m-1", "m-2", "m-3", "m-4", "m-5"),
                collectes.stream().map(GraylogMessageDto::idGraylog).toList());
    }

    @Test
    void shouldPersistCheckpointPreventDuplicatesHandleLateEventsAndTriggerDetectionEngine() {
        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);
        String t1 = formaterIso(maintenant.minusSeconds(30));
        String t2 = formaterIso(maintenant.minusSeconds(20));
        String t3 = formaterIso(maintenant.minusSeconds(10));
        String tLate = formaterIso(maintenant.minusSeconds(12));
        String tNormal = formaterIso(maintenant.minusSeconds(5));

        AtomicInteger cycle = new AtomicInteger(0);
        mockServer.createContext("/api/views/search/sync", exchange -> {
            int tour = cycle.getAndIncrement();
            List<String> messages;
            if (tour == 0) {
                // Cycle 1 : 3 échecs SSH en 20s -> déclenche la règle CRITIQUE (seuil = 3 en 60s) + 1 log normal
                messages = List.of(
                        creerMessageJson("ssh-1", t1, "ubuntu-vm", "sshd: Failed password for root from 198.51.100.9 port 22", 3),
                        creerMessageJson("ssh-2", t2, "ubuntu-vm", "sshd: Failed password for root from 198.51.100.9 port 22", 3),
                        creerMessageJson("ssh-3", t3, "ubuntu-vm", "sshd: Failed password for root from 198.51.100.9 port 22", 3),
                        creerMessageJson("info-1", tNormal, "ubuntu-vm", "systemd: Started daily apt download activities", 6)
                );
            } else {
                // Cycle 2 (avec overlap) : renvoie les messages déjà vus + 1 événement arrivé en retard (tLate)
                messages = List.of(
                        creerMessageJson("ssh-3", t3, "ubuntu-vm", "sshd: Failed password for root from 198.51.100.9 port 22", 3),
                        creerMessageJson("info-1", tNormal, "ubuntu-vm", "systemd: Started daily apt download activities", 6),
                        creerMessageJson("late-sudo-1", tLate, "ubuntu-vm", "sudo: ubuntu : authentication failure", 4)
                );
            }
            GraylogClientTest.repondreJson(exchange, 200,
                    GraylogClientTest.construireReponseViews(messages, messages.size()));
        });
        mockServer.start();

        InMemoryCheckpointRepo checkpointRepo = new InMemoryCheckpointRepo();
        InMemoryRegleRepo regleRepo = new InMemoryRegleRepo();
        InMemoryAlerteRepo alerteRepo = new InMemoryAlerteRepo();
        InMemorySystemeRepo systemeRepo = new InMemorySystemeRepo();
        InMemoryIncidentRepo incidentRepo = new InMemoryIncidentRepo();
        UtilisateurRepository userRepo = new UtilisateurRepository();

        Utilisateur admin = new Utilisateur("admin", "hash", "Admin", "SW", "admin@sw.local", true);
        fixerId(admin, 1L);
        Systeme systemeUbuntu = new Systeme("Ubuntu Azure VM", "ubuntu-vm", "10.0.0.4", "LINUX", "VM Graylog");
        fixerId(systemeUbuntu, 10L);
        systemeRepo.ajouter(systemeUbuntu);

        RegleDetection regleBruteForce = new RegleDetection(
                "SSH Brute Force", "3 échecs SSH en 60s", "Failed password",
                3, 60, NiveauLog.ERREUR, SeveriteAlerte.CRITIQUE, true, admin);
        fixerId(regleBruteForce, 100L);
        regleRepo.ajouter(regleBruteForce);

        RegleDetection regleSudo = new RegleDetection(
                "Sudo Auth Failure", "Échec sudo unitaire", "sudo:",
                1, 60, NiveauLog.AVERTISSEMENT, SeveriteAlerte.MOYENNE, true, admin);
        fixerId(regleSudo, 101L);
        regleRepo.ajouter(regleSudo);

        GraylogConfiguration config = new GraylogConfiguration(
                baseUrl, TOKEN, STREAM_ID, 50, 60, 3_000, 5_000, 25, false);
        GraylogClient client = new GraylogClient(config);
        LogIntegrationService logIntegrationService = new LogIntegrationService(client, config);
        DetectionEngine detectionEngine = new DetectionEngine(regleRepo, alerteRepo, userRepo);
        AlertService alertService = new AlertService(alerteRepo, systemeRepo);
        IncidentService incidentService = new IncidentService(incidentRepo, alerteRepo, userRepo);
        LogAnalysisService analysisService = new LogAnalysisService(
                logIntegrationService, config, checkpointRepo,
                detectionEngine, alertService, incidentService, incidentRepo);

        // Cycle 1 : 4 logs collectés -> 1 alerte CRITIQUE + 1 incident URGENTE (pas d'incident pour info-1)
        ResultatAnalyseDto res1 = analysisService.collecterEtAnalyserIncremental();
        assertEquals(4, res1.logsAnalyses());
        assertEquals(1, res1.alertesGenerees());
        assertEquals(1, res1.incidentsCrees());
        assertEquals(1, alerteRepo.alertes.size());
        assertEquals(1, incidentRepo.incidents.size());

        Optional<CollecteCheckpoint> cp1 = checkpointRepo.trouverParCleFlux(STREAM_ID);
        assertTrue(cp1.isPresent());
        assertNotNull(cp1.get().getDernierHorodatage());
        assertTrue(cp1.get().extraireIdsFenetre().contains("ssh-3"));
        assertTrue(cp1.get().extraireIdsFenetre().contains("info-1"));

        // Cycle 2 : ssh-3 et info-1 sont ignorés (dédupliqués via checkpoint), seul late-sudo-1 est analysé
        // late-sudo-1 génère une alerte MOYENNE -> AUCUN nouvel incident créé automatiquement
        ResultatAnalyseDto res2 = analysisService.collecterEtAnalyserIncremental();
        assertEquals(1, res2.logsAnalyses());
        assertEquals(1, res2.alertesGenerees());
        assertEquals(0, res2.incidentsCrees());
        assertEquals(2, alerteRepo.alertes.size());
        assertEquals(1, incidentRepo.incidents.size());
        assertTrue(checkpointRepo.trouverParCleFlux(STREAM_ID).orElseThrow()
                .extraireIdsFenetre().contains("late-sudo-1"));
    }

    @Test
    void shouldNotAdvanceCheckpointWhenProcessingFails() {
        mockServer.createContext("/api/views/search/sync", exchange ->
                GraylogClientTest.repondreJson(exchange, 500, "{\"message\":\"Internal error\"}"));
        mockServer.start();

        InMemoryCheckpointRepo checkpointRepo = new InMemoryCheckpointRepo();
        GraylogConfiguration config = new GraylogConfiguration(
                baseUrl, TOKEN, STREAM_ID, 50, 60, 3_000, 5_000, 5, false);
        GraylogClient client = new GraylogClient(config);
        LogIntegrationService logIntegrationService = new LogIntegrationService(client, config);
        LogAnalysisService analysisService = new LogAnalysisService(
                logIntegrationService, config, checkpointRepo,
                new DetectionEngine(), new AlertService(), new IncidentService(), new IncidentRepository());

        assertThrows(RuntimeException.class, analysisService::collecterEtAnalyserIncremental);
        assertTrue(checkpointRepo.trouverParCleFlux(STREAM_ID).isEmpty());
    }

    private static String creerMessageJson(String id, String timestamp, String source, String message, int level) {
        return """
                {
                  "index": "graylog_0",
                  "message": {
                    "_id": "%s",
                    "timestamp": "%s",
                    "source": "%s",
                    "message": "%s",
                    "facility": "auth",
                    "level": %d
                  }
                }""".formatted(id, timestamp, source, message, level);
    }

    private static String formaterIso(LocalDateTime dt) {
        return dt.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_INSTANT);
    }

    @SuppressWarnings("unchecked")
    private static int extraireOffsetRequete(Map<String, Object> req) {
        List<Object> queries = (List<Object>) req.get("queries");
        Map<String, Object> q0 = (Map<String, Object>) queries.get(0);
        List<Object> st = (List<Object>) q0.get("search_types");
        Map<String, Object> st0 = (Map<String, Object>) st.get(0);
        return ((Number) st0.get("offset")).intValue();
    }

    @SuppressWarnings("unchecked")
    private static int extraireLimitRequete(Map<String, Object> req) {
        List<Object> queries = (List<Object>) req.get("queries");
        Map<String, Object> q0 = (Map<String, Object>) queries.get(0);
        List<Object> st = (List<Object>) q0.get("search_types");
        Map<String, Object> st0 = (Map<String, Object>) st.get(0);
        return ((Number) st0.get("limit")).intValue();
    }

    private static void fixerId(Object entite, Long id) {
        try {
            Field champ = entite.getClass().getDeclaredField("id");
            champ.setAccessible(true);
            champ.set(entite, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class InMemoryCheckpointRepo extends CollecteCheckpointRepository {
        private final Map<String, CollecteCheckpoint> store = new HashMap<>();

        @Override
        public Optional<CollecteCheckpoint> trouverParCleFlux(String cleFlux) {
            return Optional.ofNullable(store.get(cleFlux));
        }

        @Override
        public CollecteCheckpoint enregistrer(CollecteCheckpoint checkpoint) {
            store.put(checkpoint.getCleFlux(), checkpoint);
            return checkpoint;
        }
    }

    private static final class InMemoryRegleRepo extends RegleDetectionRepository {
        private final List<RegleDetection> regles = new ArrayList<>();

        void ajouter(RegleDetection regle) {
            regles.add(regle);
        }

        @Override
        public List<RegleDetection> trouverActives() {
            return regles.stream().filter(RegleDetection::isActive).toList();
        }
    }

    private static final class InMemorySystemeRepo extends SystemeRepository {
        private final List<Systeme> systemes = new ArrayList<>();

        void ajouter(Systeme systeme) {
            systemes.add(systeme);
        }

        @Override
        public Optional<Systeme> trouverParSource(String source) {
            return systemes.stream().filter(s -> s.correspondA(source)).findFirst();
        }
    }

    private static final class InMemoryAlerteRepo extends AlerteRepository {
        private final AtomicLong seq = new AtomicLong(1);
        private final List<Alerte> alertes = new ArrayList<>();

        @Override
        public boolean existeAlertePourLog(Long regleId, String idLogGraylog) {
            return alertes.stream().anyMatch(a ->
                    a.getRegle().getId().equals(regleId)
                            && a.getIdentifiantsLogsGraylog().contains(idLogGraylog));
        }

        @Override
        public Alerte enregistrer(Alerte alerte) {
            fixerId(alerte, seq.getAndIncrement());
            alertes.add(alerte);
            return alerte;
        }
    }

    private static final class InMemoryIncidentRepo extends IncidentRepository {
        private final AtomicLong seq = new AtomicLong(1);
        private final List<Incident> incidents = new ArrayList<>();

        @Override
        public boolean existeParAlerte(Long alerteId) {
            return incidents.stream().anyMatch(i -> alerteId.equals(i.getAlerte().getId()));
        }

        @Override
        public Incident enregistrer(Incident incident) {
            fixerId(incident, seq.getAndIncrement());
            incidents.add(incident);
            return incident;
        }
    }
}
