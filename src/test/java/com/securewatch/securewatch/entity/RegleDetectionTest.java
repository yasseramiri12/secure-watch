package com.securewatch.securewatch.entity;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.model.Log;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegleDetectionTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 17, 12, 0, 0);

    private static RegleDetection creerRegle(int seuil, int fenetreSecondes, boolean active) {
        Utilisateur createur = new Utilisateur("admin", "hash", "Admin", "Root", "admin@sw.local", true);
        return new RegleDetection(
                "Test E2E",
                "Description",
                "SECUREWATCH_E2E_TEST",
                seuil,
                fenetreSecondes,
                NiveauLog.INFORMATION,
                SeveriteAlerte.CRITIQUE,
                active,
                createur);
    }

    private static Log creerLog(String id, int offsetSecondes, NiveauLog niveau, String message) {
        return new Log(id, T0.plusSeconds(offsetSecondes), "Yasser-VM", message, niveau, Map.of());
    }

    @Test
    void shouldReturnEmptyWhenInactiveOrNullOrEmptyLogs() {
        RegleDetection inactive = creerRegle(1, 60, false);
        RegleDetection active = creerRegle(1, 60, true);
        Log match = creerLog("1", 0, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST");

        assertTrue(inactive.evaluer(List.of(match)).isEmpty());
        assertTrue(active.evaluer(null).isEmpty());
        assertTrue(active.evaluer(List.of()).isEmpty());
    }

    @Test
    void shouldRespectInclusiveWindowBoundaryAndReturnUnmodifiableList() {
        RegleDetection regle = creerRegle(3, 60, true);
        List<Log> logs = new ArrayList<>(List.of(
                creerLog("1", 60, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST a"),
                creerLog("2", 0, NiveauLog.ERREUR, "securewatch_e2e_test b"),
                creerLog("3", 30, NiveauLog.CRITIQUE, "SECUREWATCH_E2E_TEST c")
        ));
        List<Log> copieOrdreOriginal = List.copyOf(logs);

        List<Log> resultat = regle.evaluer(logs);

        assertEquals(3, resultat.size());
        assertEquals(copieOrdreOriginal, logs);
        assertThrows(UnsupportedOperationException.class, () -> resultat.add(logs.getFirst()));
    }

    @Test
    void shouldNotTriggerWhenWindowExceededOrBelowThresholdOrBelowLevel() {
        RegleDetection regle = creerRegle(3, 60, true);

        List<Log> horsFenetre = List.of(
                creerLog("1", 0, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("2", 30, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("3", 61, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST")
        );
        assertTrue(regle.evaluer(horsFenetre).isEmpty());

        List<Log> sousSeuil = List.of(
                creerLog("1", 0, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("2", 30, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST")
        );
        assertTrue(regle.evaluer(sousSeuil).isEmpty());

        List<Log> niveauInsuffisant = List.of(
                creerLog("1", 0, NiveauLog.DEBOGAGE, "SECUREWATCH_E2E_TEST"),
                creerLog("2", 10, NiveauLog.DEBOGAGE, "SECUREWATCH_E2E_TEST"),
                creerLog("3", 20, NiveauLog.DEBOGAGE, "SECUREWATCH_E2E_TEST")
        );
        assertTrue(regle.evaluer(niveauInsuffisant).isEmpty());
    }

    @Test
    void shouldExtractMatchingClusterFromLargerStream() {
        RegleDetection regle = creerRegle(3, 60, true);
        List<Log> logs = List.of(
                creerLog("1", 0, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("2", 10, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("3", 20, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("4", 300, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST"),
                creerLog("5", 310, NiveauLog.INFORMATION, "SECUREWATCH_E2E_TEST")
        );

        List<Log> resultat = regle.evaluer(logs);
        assertEquals(List.of("1", "2", "3"), resultat.stream().map(Log::getIdGraylog).toList());
    }
}
