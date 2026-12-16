package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.integration.GraylogClient;
import com.securewatch.securewatch.integration.GraylogConfiguration;
import com.securewatch.securewatch.integration.GraylogSearchPage;
import com.securewatch.securewatch.model.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class LogIntegrationService {

    private static final int FENETRE_RECENTE_MINUTES = 15;
    private static final int MAX_PAGES_PAR_COLLECTE = 50;

    @Inject
    private GraylogClient graylogClient;

    @Inject
    private GraylogConfiguration configuration;

    public LogIntegrationService() {
    }

    public LogIntegrationService(GraylogClient graylogClient, GraylogConfiguration configuration) {
        this.graylogClient = Objects.requireNonNull(graylogClient, "Le client Graylog est obligatoire.");
        this.configuration = Objects.requireNonNull(configuration, "La configuration Graylog est obligatoire.");
    }

    public List<GraylogMessageDto> collecterMessagesPlage(LocalDateTime debut, LocalDateTime fin) {
        Objects.requireNonNull(debut, "La date de début est obligatoire.");
        Objects.requireNonNull(fin, "La date de fin est obligatoire.");
        if (fin.isBefore(debut)) {
            throw new IllegalArgumentException("La date de fin doit être postérieure ou égale au début.");
        }

        String streamId = configuration.getStreamId();
        int taillePage = configuration.getPageSize();
        int offset = 0;
        int pagesLues = 0;

        Map<String, GraylogMessageDto> messagesUniques = new LinkedHashMap<>();

        while (pagesLues < MAX_PAGES_PAR_COLLECTE) {
            GraylogSearchPage page = graylogClient.rechercherPageMessages(
                    "*", streamId, debut, fin, offset, taillePage, true);
            List<GraylogMessageDto> lot = page.messages();
            if (lot.isEmpty()) {
                break;
            }
            for (GraylogMessageDto message : lot) {
                messagesUniques.putIfAbsent(message.idGraylog(), message);
            }
            offset += lot.size();
            pagesLues++;
            if (offset >= page.totalResults() || lot.size() < taillePage) {
                break;
            }
        }

        return new ArrayList<>(messagesUniques.values());
    }

    public GraylogSearchPage rechercherPageEvenementsSecurite(String requete, LocalDateTime debut,
                                                              LocalDateTime fin, int offset, int limit) {
        Objects.requireNonNull(debut, "La date de début est obligatoire.");
        Objects.requireNonNull(fin, "La date de fin est obligatoire.");
        return graylogClient.rechercherPageMessages(
                requete, configuration.getStreamId(), debut, fin, offset, limit, false);
    }

    public List<Log> consulterLogs(LocalDateTime debut, LocalDateTime fin) {
        Objects.requireNonNull(debut, "La date de début est obligatoire.");
        Objects.requireNonNull(fin, "La date de fin est obligatoire.");
        return collecterMessagesPlage(debut, fin).stream()
                .map(GraylogMessageDto::versLog)
                .toList();
    }

    public List<Log> rechercherLogs(String requete, LocalDateTime debut, LocalDateTime fin,
                                    NiveauLog niveauMinimal) {
        Objects.requireNonNull(debut, "La date de début est obligatoire.");
        Objects.requireNonNull(fin, "La date de fin est obligatoire.");
        return graylogClient.rechercherLogs(requete, debut, fin, niveauMinimal);
    }

    public Optional<Log> consulterDetailsEvenement(String idMessage) {
        Objects.requireNonNull(idMessage, "L'identifiant du message est obligatoire.");
        return graylogClient.recupererLog(idMessage);
    }

    public List<Log> recupererLogsRecents() {
        LocalDateTime fin = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime debut = fin.minusMinutes(FENETRE_RECENTE_MINUTES);
        return consulterLogs(debut, fin);
    }
}
