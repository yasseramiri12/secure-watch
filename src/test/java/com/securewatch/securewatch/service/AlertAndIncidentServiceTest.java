package com.securewatch.securewatch.service;

import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.entity.Incident;
import com.securewatch.securewatch.entity.RegleDetection;
import com.securewatch.securewatch.entity.Systeme;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.PrioriteIncident;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.enumeration.StatutIncident;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.model.Log;
import com.securewatch.securewatch.repository.AlerteRepository;
import com.securewatch.securewatch.repository.IncidentRepository;
import com.securewatch.securewatch.repository.SystemeRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertAndIncidentServiceTest {

    @Test
    void shouldMatchSystemByHostnameOrIpAndDeduplicateAlerts() throws Exception {
        InMemorySystemeRepo systemeRepo = new InMemorySystemeRepo();
        Systeme yasserVm = new Systeme("Yasser-VM", "Yasser-VM", "10.0.0.4", "LINUX_SERVER", "Ubuntu");
        fixerId(yasserVm, 1L);
        systemeRepo.enregistrer(yasserVm);

        InMemoryAlerteRepo alerteRepo = new InMemoryAlerteRepo();
        AlertService alertService = new AlertService(alerteRepo, systemeRepo);

        Utilisateur admin = new Utilisateur("admin", "hash", "Admin", "Root", "admin@sw.local", true);
        RegleDetection regle = new RegleDetection(
                "E2E", "desc", "SECUREWATCH_E2E_TEST", 1, 300,
                NiveauLog.INFORMATION, SeveriteAlerte.CRITIQUE, true, admin);
        fixerId(regle, 10L);

        Log logParHote = new Log("g-1", LocalDateTime.now(), "yasser-vm",
                "SECUREWATCH_E2E_TEST", NiveauLog.INFORMATION, Map.of());
        Optional<Alerte> optAlerte = alertService.genererAlerte(regle, List.of(logParHote));
        assertTrue(optAlerte.isPresent());
        assertEquals(yasserVm.getId(), optAlerte.get().getSysteme().getId());

        // Second call with the same log ID must be deduplicated
        assertTrue(alertService.genererAlerte(regle, List.of(logParHote)).isEmpty());

        // Log matching by IP address also resolves the system
        Log logParIp = new Log("g-2", LocalDateTime.now(), "10.0.0.4",
                "SECUREWATCH_E2E_TEST", NiveauLog.INFORMATION, Map.of());
        assertTrue(alertService.genererAlerte(regle, List.of(logParIp)).isPresent());

        // Unknown source must not create an alert
        Log logInconnu = new Log("g-3", LocalDateTime.now(), "unknown-host",
                "SECUREWATCH_E2E_TEST", NiveauLog.INFORMATION, Map.of());
        assertTrue(alertService.genererAlerte(regle, List.of(logInconnu)).isEmpty());
    }

    @Test
    void shouldCreateIncidentAndRejectDuplicatesAndEnforceLifecycle() throws Exception {
        InMemoryIncidentRepo incidentRepo = new InMemoryIncidentRepo();
        InMemoryAlerteRepo alerteRepo = new InMemoryAlerteRepo();
        InMemoryUtilisateurRepo userRepo = new InMemoryUtilisateurRepo();

        Utilisateur admin = new Utilisateur("admin", "hash", "Admin", "Root", "admin@sw.local", true);
        fixerId(admin, 1L);
        userRepo.save(admin);

        Systeme systeme = new Systeme("Yasser-VM", "Yasser-VM", "10.0.0.4", "LINUX_SERVER", null);
        RegleDetection regle = new RegleDetection(
                "E2E", null, "SECUREWATCH_E2E_TEST", 1, 300,
                NiveauLog.INFORMATION, SeveriteAlerte.CRITIQUE, true, admin);
        Alerte alerte = new Alerte("Alerte E2E", "desc", SeveriteAlerte.CRITIQUE, systeme, regle, List.of("g-1"));
        fixerId(alerte, 100L);
        alerteRepo.enregistrer(alerte);

        IncidentService incidentService = new IncidentService(incidentRepo, alerteRepo, userRepo);
        Incident incident = incidentService.creerIncidentAutomatique(alerte, PrioriteIncident.URGENTE);
        assertNotNull(incident.getId());
        assertEquals(StatutIncident.OUVERT, incident.getStatut());
        assertEquals(PrioriteIncident.URGENTE, incident.getPriorite());
        assertTrue(incident.getReference().startsWith("INC-"));
        assertTrue(incident.getReference().length() <= 30);

        // Duplicate incident for the same alert must throw ConflitException
        assertThrows(ConflitException.class,
                () -> incidentService.creerIncidentDepuisAlerte(100L, PrioriteIncident.HAUTE, null));

        // Lifecycle transitions + closure
        incidentService.attribuerIncident(incident.getId(), 1L, 1L);
        incidentService.modifierStatutIncident(incident.getId(), StatutIncident.EN_COURS, 1L);
        incidentService.ajouterCommentaire(incident.getId(), "Pris en charge", 1L);
        incidentService.cloturerIncident(incident.getId(), 1L);

        assertEquals(StatutIncident.CLOTURE, incident.getStatut());
        assertNotNull(incident.getDateCloture());
        assertEquals(3, incident.getHistorique().size());
        assertEquals(1, incident.getCommentaires().size());
        assertThrows(IllegalStateException.class,
                () -> incidentService.modifierStatutIncident(incident.getId(), StatutIncident.OUVERT, 1L));
    }

    private static void fixerId(Object entite, Long id) throws ReflectiveOperationException {
        Field champ = entite.getClass().getDeclaredField("id");
        champ.setAccessible(true);
        champ.set(entite, id);
    }

    private static final class InMemorySystemeRepo extends SystemeRepository {
        private final List<Systeme> store = new ArrayList<>();

        @Override
        public Systeme enregistrer(Systeme systeme) {
            store.add(systeme);
            return systeme;
        }

        @Override
        public Optional<Systeme> trouverParSource(String source) {
            String norm = source.trim().toLowerCase(Locale.ROOT);
            return store.stream()
                    .filter(s -> s.getNomHote().equals(norm)
                            || (s.getAdresseIP() != null && s.getAdresseIP().toLowerCase(Locale.ROOT).equals(norm)))
                    .findFirst();
        }
    }

    private static final class InMemoryAlerteRepo extends AlerteRepository {
        private final AtomicLong seq = new AtomicLong(1);
        private final Map<Long, Alerte> store = new HashMap<>();

        @Override
        public Alerte enregistrer(Alerte alerte) {
            try {
                if (alerte.getId() == null) {
                    fixerId(alerte, seq.getAndIncrement());
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            store.put(alerte.getId(), alerte);
            return alerte;
        }

        @Override
        public Optional<Alerte> trouverParId(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existeAlertePourLog(Long regleId, String idLogGraylog) {
            return store.values().stream()
                    .anyMatch(a -> a.getRegle().getId().equals(regleId)
                            && a.getIdentifiantsLogsGraylog().contains(idLogGraylog));
        }
    }

    private static final class InMemoryIncidentRepo extends IncidentRepository {
        private final AtomicLong seq = new AtomicLong(1);
        private final Map<Long, Incident> store = new HashMap<>();

        @Override
        public Incident enregistrer(Incident incident) {
            try {
                if (incident.getId() == null) {
                    fixerId(incident, seq.getAndIncrement());
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            store.put(incident.getId(), incident);
            return incident;
        }

        @Override
        public Optional<Incident> trouverParId(Long id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existeParAlerte(Long alerteId) {
            return store.values().stream()
                    .anyMatch(i -> i.getAlerte().getId().equals(alerteId));
        }
    }

    private static final class InMemoryUtilisateurRepo extends UtilisateurRepository {
        private final Map<Long, Utilisateur> store = new HashMap<>();

        void save(Utilisateur u) {
            store.put(u.getId(), u);
        }

        @Override
        public Optional<Utilisateur> trouverParId(Long id) {
            return Optional.ofNullable(store.get(id));
        }
    }
}
