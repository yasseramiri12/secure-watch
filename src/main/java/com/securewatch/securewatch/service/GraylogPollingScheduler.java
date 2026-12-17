package com.securewatch.securewatch.service;

import com.securewatch.securewatch.integration.GraylogConfiguration;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.Timeout;
import jakarta.ejb.Timer;
import jakarta.ejb.TimerConfig;
import jakarta.ejb.TimerService;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

@Singleton
@Startup
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class GraylogPollingScheduler {

    private static final Logger LOGGER = Logger.getLogger(GraylogPollingScheduler.class.getName());
    private static final long DELAI_INITIAL_MS = 10_000L;

    private final AtomicBoolean collecteEnCours = new AtomicBoolean(false);

    @Resource
    private TimerService timerService;

    @Inject
    private GraylogConfiguration configuration;

    @Inject
    private LogAnalysisService logAnalysisService;

    @PostConstruct
    public void demarrerPlanification() {
        if (configuration == null || !configuration.isPollingEnabled()) {
            LOGGER.info("Collecte périodique Graylog désactivée (GRAYLOG_API_URL / GRAYLOG_API_TOKEN non configurés ou GRAYLOG_POLLING_ENABLED=false).");
            return;
        }

        long intervalleMs = configuration.getPollIntervalSeconds() * 1000L;
        TimerConfig timerConfig = new TimerConfig("SecureWatch-Graylog-Poller", false);
        timerService.createIntervalTimer(DELAI_INITIAL_MS, intervalleMs, timerConfig);
        LOGGER.log(Level.INFO,
                "Collecte périodique Graylog planifiée toutes les {0} secondes.",
                configuration.getPollIntervalSeconds());
    }

    @PreDestroy
    public void arreterPlanification() {
        if (timerService == null) {
            return;
        }
        for (Timer timer : timerService.getTimers()) {
            timer.cancel();
        }
        LOGGER.info("Collecte périodique Graylog arrêtée proprement.");
    }

    @Timeout
    public void executerCollectePeriodique(Timer timer) {
        if (!collecteEnCours.compareAndSet(false, true)) {
            LOGGER.fine("Cycle de collecte Graylog ignoré : exécution précédente encore en cours.");
            return;
        }
        try {
            logAnalysisService.collecterEtAnalyserIncremental();
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Échec du cycle de collecte Graylog : {0}", e.getMessage());
        } finally {
            collecteEnCours.set(false);
        }
    }
}
