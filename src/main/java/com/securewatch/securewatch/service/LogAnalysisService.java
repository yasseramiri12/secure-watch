package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import com.securewatch.securewatch.dto.ResultatAnalyseDto;
import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.entity.CollecteCheckpoint;
import com.securewatch.securewatch.entity.RegleDetection;
import com.securewatch.securewatch.enumeration.PrioriteIncident;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.integration.GraylogConfiguration;
import com.securewatch.securewatch.model.Log;
import com.securewatch.securewatch.repository.CollecteCheckpointRepository;
import com.securewatch.securewatch.repository.IncidentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
@Transactional
public class LogAnalysisService {

    private static final Logger LOGGER = Logger.getLogger(LogAnalysisService.class.getName());
    private static final String CLE_FLUX_GLOBAL = "GLOBAL";
    private static final int FENETRE_INITIALE_MINUTES = 15;

    @Inject
    private LogIntegrationService logIntegrationService;

    @Inject
    private GraylogConfiguration graylogConfiguration;

    @Inject
    private CollecteCheckpointRepository checkpointRepository;

    @Inject
    private DetectionEngine detectionEngine;

    @Inject
    private AlertService alertService;

    @Inject
    private IncidentService incidentService;

    @Inject
    private IncidentRepository incidentRepository;

    public LogAnalysisService() {
    }

    public LogAnalysisService(LogIntegrationService logIntegrationService,
                              GraylogConfiguration graylogConfiguration,
                              CollecteCheckpointRepository checkpointRepository,
                              DetectionEngine detectionEngine,
                              AlertService alertService,
                              IncidentService incidentService,
                              IncidentRepository incidentRepository) {
        this.logIntegrationService = logIntegrationService;
        this.graylogConfiguration = graylogConfiguration;
        this.checkpointRepository = checkpointRepository;
        this.detectionEngine = detectionEngine;
        this.alertService = alertService;
        this.incidentService = incidentService;
        this.incidentRepository = incidentRepository;
    }

    public ResultatAnalyseDto lancerAnalyse() {
        return collecterEtAnalyserIncremental();
    }

    public ResultatAnalyseDto collecterEtAnalyserIncremental() {
        LocalDateTime maintenant = LocalDateTime.now(ZoneOffset.UTC);
        String cleFlux = determinerCleFlux();

        Optional<CollecteCheckpoint> optCheckpoint = checkpointRepository.trouverParCleFlux(cleFlux);
        int overlapSecondes = graylogConfiguration != null ? graylogConfiguration.getOverlapSeconds() : 5;

        LocalDateTime debutRecherche;
        Set<String> idsDejaTraites = new LinkedHashSet<>();

        if (optCheckpoint.isPresent()) {
            CollecteCheckpoint existant = optCheckpoint.get();
            debutRecherche = existant.getDernierHorodatage().minusSeconds(overlapSecondes);
            if (debutRecherche.isAfter(maintenant)) {
                debutRecherche = maintenant.minusSeconds(Math.max(1, overlapSecondes));
            }
            idsDejaTraites.addAll(existant.extraireIdsFenetre());
            if (existant.getDernierIdGraylog() != null) {
                idsDejaTraites.add(existant.getDernierIdGraylog());
            }
        } else {
            debutRecherche = maintenant.minusMinutes(FENETRE_INITIALE_MINUTES);
        }

        List<GraylogMessageDto> messagesCollectes = logIntegrationService.collecterMessagesPlage(
                debutRecherche, maintenant);

        List<GraylogMessageDto> nouveauxMessages = new ArrayList<>();
        for (GraylogMessageDto msg : messagesCollectes) {
            if (!idsDejaTraites.contains(msg.idGraylog())) {
                nouveauxMessages.add(msg);
            }
        }

        List<Log> logs = nouveauxMessages.stream()
                .map(GraylogMessageDto::versLog)
                .toList();

        ResultatAnalyseDto resultat = analyserLogs(logs);

        mettreAJourCheckpoint(cleFlux, optCheckpoint.orElse(null),
                messagesCollectes, nouveauxMessages, maintenant, overlapSecondes);

        return resultat;
    }

    public ResultatAnalyseDto analyserLogs(List<Log> logs) {
        if (logs == null || logs.isEmpty()) {
            return new ResultatAnalyseDto(0, 0, 0, 0);
        }

        Map<RegleDetection, List<Log>> declenchements = detectionEngine.detecter(logs);
        int alertesGenerees = 0;
        int incidentsCrees = 0;

        for (Map.Entry<RegleDetection, List<Log>> entree : declenchements.entrySet()) {
            Optional<Alerte> optAlerte = alertService.genererAlerte(entree.getKey(), entree.getValue());
            if (optAlerte.isPresent()) {
                alertesGenerees++;
                Alerte alerte = optAlerte.get();
                if (alerte.getSeverite() == SeveriteAlerte.CRITIQUE
                        && (alerte.getId() == null || !incidentRepository.existeParAlerte(alerte.getId()))) {
                    incidentService.creerIncidentAutomatique(alerte, PrioriteIncident.URGENTE);
                    incidentsCrees++;
                }
            }
        }

        LOGGER.log(Level.INFO,
                "Analyse terminée : logs={0}, règlesDéclenchées={1}, alertes={2}, incidents={3}",
                new Object[]{logs.size(), declenchements.size(), alertesGenerees, incidentsCrees});

        return new ResultatAnalyseDto(logs.size(), declenchements.size(), alertesGenerees, incidentsCrees);
    }

    private void mettreAJourCheckpoint(String cleFlux,
                                       CollecteCheckpoint existant,
                                       List<GraylogMessageDto> tousMessagesFenetre,
                                       List<GraylogMessageDto> nouveauxMessages,
                                       LocalDateTime dateExecution,
                                       int overlapSecondes) {
        if (nouveauxMessages.isEmpty()) {
            if (existant != null) {
                existant.marquerExecutionSansNouveauMessage(dateExecution);
            } else {
                checkpointRepository.enregistrer(new CollecteCheckpoint(
                        cleFlux, dateExecution, null, List.of(), dateExecution));
            }
            return;
        }

        LocalDateTime maxHorodatage = existant != null ? existant.getDernierHorodatage() : null;
        String dernierId = existant != null ? existant.getDernierIdGraylog() : null;

        for (GraylogMessageDto msg : nouveauxMessages) {
            if (maxHorodatage == null || !msg.timestamp().isBefore(maxHorodatage)) {
                maxHorodatage = msg.timestamp();
                dernierId = msg.idGraylog();
            }
        }

        LocalDateTime seuilFenetre = maxHorodatage.minus(Duration.ofSeconds(Math.max(overlapSecondes, 5L) * 2L));
        Set<String> idsRecents = new LinkedHashSet<>();
        if (existant != null) {
            idsRecents.addAll(existant.extraireIdsFenetre());
        }
        for (GraylogMessageDto msg : tousMessagesFenetre) {
            if (!msg.timestamp().isBefore(seuilFenetre)) {
                idsRecents.add(msg.idGraylog());
            }
        }
        for (GraylogMessageDto msg : nouveauxMessages) {
            idsRecents.add(msg.idGraylog());
        }

        if (existant == null) {
            checkpointRepository.enregistrer(new CollecteCheckpoint(
                    cleFlux, maxHorodatage, dernierId, idsRecents, dateExecution));
        } else {
            existant.avancer(maxHorodatage, dernierId, idsRecents, dateExecution);
        }
    }

    private String determinerCleFlux() {
        if (graylogConfiguration == null || graylogConfiguration.getStreamId() == null
                || graylogConfiguration.getStreamId().isBlank()) {
            return CLE_FLUX_GLOBAL;
        }
        return graylogConfiguration.getStreamId();
    }
}
