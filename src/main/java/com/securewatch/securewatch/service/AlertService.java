package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.AlerteDto;
import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.entity.RegleDetection;
import com.securewatch.securewatch.entity.Systeme;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.model.Log;
import com.securewatch.securewatch.repository.AlerteRepository;
import com.securewatch.securewatch.repository.SystemeRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
@Transactional
public class AlertService {

    private static final Logger LOGGER = Logger.getLogger(AlertService.class.getName());

    @Inject
    private AlerteRepository alerteRepository;

    @Inject
    private SystemeRepository systemeRepository;

    public AlertService() {
    }

    public AlertService(AlerteRepository alerteRepository, SystemeRepository systemeRepository) {
        this.alerteRepository = alerteRepository;
        this.systemeRepository = systemeRepository;
    }

    public Optional<Alerte> genererAlerte(RegleDetection regle, List<Log> logsSuspects) {
        Objects.requireNonNull(regle, "La règle est obligatoire.");
        Objects.requireNonNull(logsSuspects, "Les logs suspects sont obligatoires.");

        List<Log> nouveauxLogs = new ArrayList<>();
        for (Log log : logsSuspects) {
            if (!alerteRepository.existeAlertePourLog(regle.getId(), log.getIdGraylog())) {
                nouveauxLogs.add(log);
            }
        }
        if (nouveauxLogs.isEmpty()) {
            return Optional.empty();
        }

        Optional<Systeme> optSysteme = resoudreSysteme(nouveauxLogs);
        if (optSysteme.isEmpty()) {
            LOGGER.log(Level.WARNING,
                    "Alerte ignorée pour la règle {0} : aucun système correspondant à la source.",
                    regle.getNom());
            return Optional.empty();
        }

        List<String> idsLogs = nouveauxLogs.stream()
                .map(Log::getIdGraylog)
                .toList();

        String titre = "Alerte : " + regle.getNom();
        if (titre.length() > 150) {
            titre = titre.substring(0, 150);
        }
        String description = nouveauxLogs.size() + " événement(s) détecté(s) pour le critère : "
                + regle.getCritere();
        if (description.length() > 1000) {
            description = description.substring(0, 1000);
        }

        Alerte alerte = new Alerte(
                titre,
                description,
                regle.getSeveriteAlerte(),
                optSysteme.get(),
                regle,
                idsLogs);
        alerteRepository.enregistrer(alerte);
        return Optional.of(alerte);
    }

    public List<AlerteDto> consulterAlertes(SeveriteAlerte severite, int debut, int taille) {
        return alerteRepository.trouverRecentes(severite, debut, taille).stream()
                .map(this::versDto)
                .toList();
    }

    public AlerteDto consulterDetailsAlerte(Long id) {
        Objects.requireNonNull(id, "L'identifiant de l'alerte est obligatoire.");
        Alerte alerte = alerteRepository.trouverAvecDetailsParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Alerte introuvable."));
        return versDto(alerte);
    }

    public Map<SeveriteAlerte, Long> obtenirStatistiquesAlertes() {
        return alerteRepository.compterParSeverite();
    }

    private Optional<Systeme> resoudreSysteme(List<Log> logs) {
        for (Log log : logs) {
            if (log.getSource() != null && !log.getSource().isBlank()) {
                Optional<Systeme> systeme = systemeRepository.trouverParSource(log.getSource());
                if (systeme.isPresent()) {
                    return systeme;
                }
            }
        }
        return Optional.empty();
    }

    private AlerteDto versDto(Alerte alerte) {
        List<String> idsLogs = alerte.getIdentifiantsLogsGraylog();
        return new AlerteDto(
                alerte.getId(),
                alerte.getTitre(),
                alerte.getDescription(),
                alerte.getSeverite(),
                alerte.getDateGeneration(),
                alerte.getSysteme().getId(),
                alerte.getSysteme().getNom(),
                alerte.getRegle().getId(),
                alerte.getRegle().getNom(),
                idsLogs.size(),
                idsLogs,
                alerte.getIncident() != null ? alerte.getIncident().getId() : null
        );
    }
}
