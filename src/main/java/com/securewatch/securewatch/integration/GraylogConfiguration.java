package com.securewatch.securewatch.integration;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

import java.net.URI;
import java.util.Objects;
import java.util.function.Function;

@ApplicationScoped
public class GraylogConfiguration {

    public static final String ENV_API_URL = "GRAYLOG_API_URL";
    public static final String ENV_LEGACY_URL = "GRAYLOG_URL";
    public static final String ENV_API_TOKEN = "GRAYLOG_API_TOKEN";
    public static final String ENV_STREAM_ID = "GRAYLOG_STREAM_ID";
    public static final String ENV_PAGE_SIZE = "GRAYLOG_PAGE_SIZE";
    public static final String ENV_POLL_INTERVAL_SECONDS = "GRAYLOG_POLL_INTERVAL_SECONDS";
    public static final String ENV_CONNECT_TIMEOUT_MS = "GRAYLOG_CONNECT_TIMEOUT_MS";
    public static final String ENV_REQUEST_TIMEOUT_MS = "GRAYLOG_REQUEST_TIMEOUT_MS";
    public static final String ENV_LEGACY_TIMEOUT_MS = "GRAYLOG_TIMEOUT_MS";
    public static final String ENV_POLLING_ENABLED = "GRAYLOG_POLLING_ENABLED";
    public static final String ENV_OVERLAP_SECONDS = "GRAYLOG_OVERLAP_SECONDS";

    private static final int DEFAUT_PAGE_SIZE = 100;
    private static final int MAX_PAGE_SIZE = 1_000;
    private static final int DEFAUT_POLL_INTERVAL_SECONDS = 60;
    private static final int MIN_POLL_INTERVAL_SECONDS = 5;
    private static final int DEFAUT_CONNECT_TIMEOUT_MS = 5_000;
    private static final int DEFAUT_REQUEST_TIMEOUT_MS = 10_000;
    private static final int DEFAUT_OVERLAP_SECONDS = 5;

    private String apiUrl;
    private String apiToken;
    private String streamId;
    private int pageSize = DEFAUT_PAGE_SIZE;
    private int pollIntervalSeconds = DEFAUT_POLL_INTERVAL_SECONDS;
    private int connectTimeoutMs = DEFAUT_CONNECT_TIMEOUT_MS;
    private int requestTimeoutMs = DEFAUT_REQUEST_TIMEOUT_MS;
    private int overlapSeconds = DEFAUT_OVERLAP_SECONDS;
    private boolean pollingEnabled;

    public GraylogConfiguration() {
    }

    public GraylogConfiguration(Function<String, String> lecteurEnvironnement) {
        chargerDepuis(Objects.requireNonNull(lecteurEnvironnement, "Le lecteur d'environnement est obligatoire."));
    }

    public GraylogConfiguration(String apiUrl, String apiToken, String streamId,
                                int pageSize, int pollIntervalSeconds,
                                int connectTimeoutMs, int requestTimeoutMs,
                                int overlapSeconds, boolean pollingEnabled) {
        this.apiUrl = normaliserUrl(apiUrl);
        this.apiToken = normaliserTexte(apiToken);
        this.streamId = normaliserTexte(streamId);
        this.pageSize = borner(pageSize, 1, MAX_PAGE_SIZE, DEFAUT_PAGE_SIZE);
        this.pollIntervalSeconds = Math.max(MIN_POLL_INTERVAL_SECONDS, pollIntervalSeconds);
        this.connectTimeoutMs = connectTimeoutMs > 0 ? connectTimeoutMs : DEFAUT_CONNECT_TIMEOUT_MS;
        this.requestTimeoutMs = requestTimeoutMs > 0 ? requestTimeoutMs : DEFAUT_REQUEST_TIMEOUT_MS;
        this.overlapSeconds = Math.max(0, overlapSeconds);
        this.pollingEnabled = pollingEnabled;
    }

    @PostConstruct
    public void initialiser() {
        chargerDepuis(System::getenv);
    }

    private void chargerDepuis(Function<String, String> env) {
        String urlBrute = env.apply(ENV_API_URL);
        if (urlBrute == null || urlBrute.isBlank()) {
            urlBrute = env.apply(ENV_LEGACY_URL);
        }
        this.apiUrl = normaliserUrl(urlBrute);
        this.apiToken = normaliserTexte(env.apply(ENV_API_TOKEN));
        this.streamId = normaliserTexte(env.apply(ENV_STREAM_ID));
        this.pageSize = borner(lireEntier(env.apply(ENV_PAGE_SIZE), DEFAUT_PAGE_SIZE),
                1, MAX_PAGE_SIZE, DEFAUT_PAGE_SIZE);
        this.pollIntervalSeconds = Math.max(MIN_POLL_INTERVAL_SECONDS,
                lireEntier(env.apply(ENV_POLL_INTERVAL_SECONDS), DEFAUT_POLL_INTERVAL_SECONDS));
        this.connectTimeoutMs = lireEntierPositif(
                env.apply(ENV_CONNECT_TIMEOUT_MS), DEFAUT_CONNECT_TIMEOUT_MS);

        String reqTimeout = env.apply(ENV_REQUEST_TIMEOUT_MS);
        if (reqTimeout == null || reqTimeout.isBlank()) {
            reqTimeout = env.apply(ENV_LEGACY_TIMEOUT_MS);
        }
        this.requestTimeoutMs = lireEntierPositif(reqTimeout, DEFAUT_REQUEST_TIMEOUT_MS);
        this.overlapSeconds = Math.max(0, lireEntier(env.apply(ENV_OVERLAP_SECONDS), DEFAUT_OVERLAP_SECONDS));

        String pollingBrut = normaliserTexte(env.apply(ENV_POLLING_ENABLED));
        if (pollingBrut == null) {
            this.pollingEnabled = estConfigure();
        } else {
            this.pollingEnabled = Boolean.parseBoolean(pollingBrut) && estConfigure();
        }
    }

    public boolean estConfigure() {
        return apiUrl != null && !apiUrl.isBlank()
                && apiToken != null && !apiToken.isBlank();
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public String getApiToken() {
        return apiToken;
    }

    public String getStreamId() {
        return streamId;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getPollIntervalSeconds() {
        return pollIntervalSeconds;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getRequestTimeoutMs() {
        return requestTimeoutMs;
    }

    public int getOverlapSeconds() {
        return overlapSeconds;
    }

    public boolean isPollingEnabled() {
        return pollingEnabled;
    }

    private static String normaliserUrl(String url) {
        String nettoyee = normaliserTexte(url);
        if (nettoyee == null) {
            return null;
        }
        String sansSlashFinal = nettoyee.replaceAll("/+$", "");
        URI uri = URI.create(sansSlashFinal);
        String schema = uri.getScheme();
        if (schema == null || (!"http".equalsIgnoreCase(schema) && !"https".equalsIgnoreCase(schema))) {
            throw new IllegalArgumentException("L'URL Graylog doit utiliser le schéma http ou https.");
        }
        return sansSlashFinal;
    }

    private static String normaliserTexte(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return valeur.trim();
    }

    private static int lireEntier(String valeur, int defaut) {
        if (valeur == null || valeur.isBlank()) {
            return defaut;
        }
        try {
            return Integer.parseInt(valeur.trim());
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    private static int lireEntierPositif(String valeur, int defaut) {
        int lu = lireEntier(valeur, defaut);
        return lu > 0 ? lu : defaut;
    }

    private static int borner(int valeur, int min, int max, int defaut) {
        if (valeur < min || valeur > max) {
            return defaut;
        }
        return valeur;
    }
}
