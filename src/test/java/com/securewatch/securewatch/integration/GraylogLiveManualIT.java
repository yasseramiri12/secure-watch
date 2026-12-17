package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test d'intégration manuel avec l'instance réelle Graylog 7.2 (via tunnel SSH ou réseau VM).
 * Exécution :
 *   $env:GRAYLOG_LIVE_TEST="true"
 *   $env:GRAYLOG_API_URL="http://127.0.0.1:9000"
 *   $env:GRAYLOG_API_TOKEN="<votre_jeton>"
 *   $env:GRAYLOG_STREAM_ID="<id_du_stream_Ubuntu_Security_Logs>"
 *   mvn -Dtest=GraylogLiveManualIT test
 */
@EnabledIfEnvironmentVariable(named = "GRAYLOG_LIVE_TEST", matches = "true")
class GraylogLiveManualIT {

    private static final Logger LOGGER = Logger.getLogger(GraylogLiveManualIT.class.getName());

    @Test
    void shouldFetchRealUbuntuSecurityEventsFromGraylog72() {
        GraylogConfiguration config = new GraylogConfiguration(System::getenv);
        assertTrue(config.estConfigure(), "GRAYLOG_API_URL et GRAYLOG_API_TOKEN doivent être définis.");

        GraylogClient client = new GraylogClient(config);
        LocalDateTime fin = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime debut = fin.minusHours(24);

        GraylogSearchPage page = client.rechercherPageMessages(
                "*", config.getStreamId(), debut, fin, 0, config.getPageSize(), false);

        assertNotNull(page);
        assertTrue(page.totalResults() >= 0);

        if (page.messages().isEmpty()) {
            LOGGER.log(Level.INFO,
                    "Connexion Graylog 7.2 réussie (HTTP 200) sur stream={0} : aucun message indexé sur les dernières 24h (total_results={1}).",
                    new Object[]{config.getStreamId(), page.totalResults()});
        } else {
            GraylogMessageDto premier = page.messages().get(0);
            LOGGER.log(Level.INFO,
                    "Connexion Graylog 7.2 réussie (HTTP 200) : {0} message(s) récupéré(s) sur {1} au total. Premier événement : id={2}, horodatage={3}, source={4}, severite={5}.",
                    new Object[]{
                            page.messages().size(),
                            page.totalResults(),
                            premier.idGraylog(),
                            premier.timestamp(),
                            premier.source(),
                            premier.severity()
                    });
            for (GraylogMessageDto msg : page.messages()) {
                assertNotNull(msg.idGraylog());
                assertNotNull(msg.timestamp());
                assertNotNull(msg.severity());
            }
        }
    }
}
