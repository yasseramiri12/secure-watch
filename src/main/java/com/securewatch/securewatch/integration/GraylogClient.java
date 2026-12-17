package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.dto.GraylogMessageDto;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.exception.GraylogException;
import com.securewatch.securewatch.model.Log;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
public class GraylogClient {

    private static final Logger LOGGER = Logger.getLogger(GraylogClient.class.getName());

    private static final String ENDPOINT_VIEWS_SEARCH_SYNC = "/api/views/search/sync";
    private static final String HEADER_X_REQUESTED_BY = "X-Requested-By";
    private static final String VALEUR_X_REQUESTED_BY = "SecureWatch";
    private static final String QUERY_ID = "sw-query";
    private static final String SEARCH_TYPE_ID = "sw-messages";
    private static final int LONGUEUR_MAX_DIAGNOSTIC_ERREUR = 500;
    private static final DateTimeFormatter FORMAT_TIMERANGE_UTC =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");

    private static final Set<String> CHAMPS_STANDARDS = Set.of(
            "_id", "timestamp", "source", "message", "level", "facility", "streams", "stream_ids"
    );

    private static final List<String> CLES_IP_SOURCE = List.of(
            "source_ip", "src_ip", "client_ip", "remote_addr", "ssh_remote_ip"
    );
    private static final List<String> CLES_NOM_UTILISATEUR = List.of(
            "username", "user", "user_name", "ssh_user", "sudo_user", "target_user"
    );

    private static final Pattern PATTERN_SSH_IP = Pattern.compile(
            "\\bfrom\\s+(\\d{1,3}(?:\\.\\d{1,3}){3}|[0-9a-fA-F:]{3,39})(?:\\s+port\\b|\\b)");
    private static final Pattern PATTERN_SSH_USER = Pattern.compile(
            "(?:(?:Failed|Accepted)\\s+(?:password|publickey|keyboard-interactive/pam)\\s+for\\s+(?:invalid user\\s+)?|Invalid user\\s+)([a-zA-Z0-9._-]+)");
    private static final Pattern PATTERN_SUDO_USER = Pattern.compile(
            "\\bsudo(?:\\[\\d+])?:\\s+([a-zA-Z0-9._-]+)\\s+:");

    @Inject
    private GraylogConfiguration configuration;

    private HttpClient httpClient;

    public GraylogClient() {
    }

    public GraylogClient(GraylogConfiguration configuration) {
        this.configuration = Objects.requireNonNull(configuration, "La configuration Graylog est obligatoire.");
        this.httpClient = creerHttpClient(configuration);
    }

    public GraylogClient(GraylogConfiguration configuration, HttpClient httpClient) {
        this.configuration = Objects.requireNonNull(configuration, "La configuration Graylog est obligatoire.");
        this.httpClient = Objects.requireNonNull(httpClient, "Le client HTTP est obligatoire.");
    }

    @PostConstruct
    public void initialiser() {
        if (this.httpClient == null && this.configuration != null) {
            this.httpClient = creerHttpClient(this.configuration);
        }
    }

    public GraylogSearchPage rechercherPageMessages(String requete, String streamId,
                                                    LocalDateTime debut, LocalDateTime fin,
                                                    int offset, int limit, boolean triAscendant) {
        Objects.requireNonNull(debut, "La date de début est obligatoire.");
        Objects.requireNonNull(fin, "La date de fin est obligatoire.");
        if (fin.isBefore(debut)) {
            throw new IllegalArgumentException("La date de fin doit être postérieure ou égale au début.");
        }
        if (offset < 0 || limit < 1) {
            throw new IllegalArgumentException("Paramètres de pagination Graylog invalides.");
        }
        verifierConfiguration();

        String payload = construirePayloadViewsSearch(
                requete, streamId, debut, fin, offset, limit, triAscendant);
        String corpsReponse = executerPostViewsSearch(payload);
        return extrairePageMessages(corpsReponse, offset, limit);
    }

    public Optional<GraylogMessageDto> recupererMessageParId(String idMessage, String streamId) {
        Objects.requireNonNull(idMessage, "L'identifiant du message est obligatoire.");
        if (idMessage.isBlank()) {
            throw new IllegalArgumentException("L'identifiant du message ne peut pas être vide.");
        }
        verifierConfiguration();

        LocalDateTime fin = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5);
        LocalDateTime debut = fin.minusDays(90);
        String requete = "_id:\"" + echaperTermeLucene(idMessage.trim()) + "\"";

        GraylogSearchPage page = rechercherPageMessages(requete, streamId, debut, fin, 0, 1, false);
        return page.messages().stream().findFirst();
    }

    public List<Log> rechercherLogs(String requete, LocalDateTime debut, LocalDateTime fin,
                                    NiveauLog niveauMinimal) {
        String filtre = construireRequeteAvecNiveau(requete, niveauMinimal);
        String streamId = configuration != null ? configuration.getStreamId() : null;
        int taillePage = configuration != null ? configuration.getPageSize() : 100;

        GraylogSearchPage page = rechercherPageMessages(
                filtre, streamId, debut, fin, 0, taillePage, false);

        return page.messages().stream()
                .map(GraylogMessageDto::versLog)
                .filter(log -> niveauMinimal == null || log.atteintNiveau(niveauMinimal))
                .toList();
    }

    public Optional<Log> recupererLog(String idMessage) {
        String streamId = configuration != null ? configuration.getStreamId() : null;
        return recupererMessageParId(idMessage, streamId).map(GraylogMessageDto::versLog);
    }

    private void verifierConfiguration() {
        if (configuration == null || !configuration.estConfigure()) {
            throw new GraylogException("Configuration Graylog incomplète : GRAYLOG_API_URL et GRAYLOG_API_TOKEN sont requis.");
        }
        if (httpClient == null) {
            httpClient = creerHttpClient(configuration);
        }
    }

    private String executerPostViewsSearch(String payloadJson) {
        URI uri = URI.create(configuration.getApiUrl() + ENDPOINT_VIEWS_SEARCH_SYNC);
        String jeton = configuration.getApiToken();
        String basicCredentials = Base64.getEncoder()
                .encodeToString((jeton + ":token").getBytes(StandardCharsets.UTF_8));
        byte[] payloadBytes = payloadJson.getBytes(StandardCharsets.UTF_8);
        int payloadSize = payloadBytes.length;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .version(HttpClient.Version.HTTP_1_1)
                .timeout(Duration.ofMillis(configuration.getRequestTimeoutMs()))
                .header("Authorization", "Basic " + basicCredentials)
                .header(HEADER_X_REQUESTED_BY, VALEUR_X_REQUESTED_BY)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(payloadBytes))
                .build();

        long debutNs = System.nanoTime();
        try {
            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long dureeMs = Duration.ofNanos(System.nanoTime() - debutNs).toMillis();
            int statut = response.statusCode();
            String body = response.body();
            int responseSize = body == null ? 0 : body.getBytes(StandardCharsets.UTF_8).length;

            if (statut == 401 || statut == 403) {
                String details = formaterCorpsErreur(body, jeton);
                LOGGER.log(Level.WARNING,
                        "Graylog HTTP {0} sur {1} en {2} ms (payload={3} o, reponse={4} o, erreur=AuthError) : {5}",
                        new Object[]{statut, ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, responseSize, details});
                throw new GraylogException("Authentification Graylog refusée (HTTP " + statut
                        + " sur " + ENDPOINT_VIEWS_SEARCH_SYNC + ") : " + details);
            }
            if (statut < 200 || statut >= 300) {
                String details = formaterCorpsErreur(body, jeton);
                LOGGER.log(Level.WARNING,
                        "Graylog HTTP {0} sur {1} en {2} ms (payload={3} o, reponse={4} o, erreur=HttpStatusError) : {5}",
                        new Object[]{statut, ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, responseSize, details});
                throw new GraylogException("Erreur de communication avec Graylog (HTTP " + statut
                        + " sur " + ENDPOINT_VIEWS_SEARCH_SYNC + ") : " + details);
            }

            LOGGER.log(Level.FINE,
                    "Graylog HTTP {0} sur {1} en {2} ms (payload={3} o, reponse={4} o)",
                    new Object[]{statut, ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, responseSize});
            return body;
        } catch (HttpTimeoutException e) {
            long dureeMs = Duration.ofNanos(System.nanoTime() - debutNs).toMillis();
            LOGGER.log(Level.WARNING,
                    "Timeout Graylog sur {0} après {1} ms (payload={2} o, erreur={3})",
                    new Object[]{ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, e.getClass().getSimpleName()});
            throw new GraylogException("Délai d'attente dépassé lors de la requête vers Graylog ("
                    + dureeMs + " ms sur " + ENDPOINT_VIEWS_SEARCH_SYNC + ").", e);
        } catch (InterruptedException e) {
            long dureeMs = Duration.ofNanos(System.nanoTime() - debutNs).toMillis();
            Thread.currentThread().interrupt();
            LOGGER.log(Level.WARNING,
                    "Requête Graylog interrompue sur {0} après {1} ms (payload={2} o, erreur={3})",
                    new Object[]{ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, e.getClass().getSimpleName()});
            throw new GraylogException("Requête vers Graylog interrompue ("
                    + ENDPOINT_VIEWS_SEARCH_SYNC + ").", e);
        } catch (IOException e) {
            long dureeMs = Duration.ofNanos(System.nanoTime() - debutNs).toMillis();
            LOGGER.log(Level.WARNING,
                    "Erreur réseau Graylog sur {0} après {1} ms (payload={2} o, erreur={3})",
                    new Object[]{ENDPOINT_VIEWS_SEARCH_SYNC, dureeMs, payloadSize, e.getClass().getSimpleName()});
            throw new GraylogException("Impossible de joindre le serveur Graylog ("
                    + e.getClass().getSimpleName() + " sur " + ENDPOINT_VIEWS_SEARCH_SYNC + ").", e);
        }
    }

    static String construirePayloadViewsSearch(String requete, String streamId,
                                               LocalDateTime debut, LocalDateTime fin,
                                               int offset, int limit, boolean triAscendant) {
        String queryString = (requete == null || requete.isBlank()) ? "*" : requete.trim();
        String fromIso = debut.atOffset(ZoneOffset.UTC).format(FORMAT_TIMERANGE_UTC);
        String toIso = fin.atOffset(ZoneOffset.UTC).format(FORMAT_TIMERANGE_UTC);
        String order = triAscendant ? "ASC" : "DESC";

        Map<String, Object> queryObject = new LinkedHashMap<>();
        queryObject.put("type", "elasticsearch");
        queryObject.put("query_string", queryString);

        Map<String, Object> timerange = new LinkedHashMap<>();
        timerange.put("type", "absolute");
        timerange.put("from", fromIso);
        timerange.put("to", toIso);

        Map<String, Object> sortEntry = new LinkedHashMap<>();
        sortEntry.put("field", "timestamp");
        sortEntry.put("order", order);

        Map<String, Object> searchType = new LinkedHashMap<>();
        searchType.put("id", SEARCH_TYPE_ID);
        searchType.put("type", "messages");
        searchType.put("limit", limit);
        searchType.put("offset", offset);
        searchType.put("sort", List.of(sortEntry));

        Map<String, Object> querySpec = new LinkedHashMap<>();
        querySpec.put("id", QUERY_ID);
        querySpec.put("query", queryObject);
        querySpec.put("timerange", timerange);

        if (streamId != null && !streamId.isBlank()) {
            Map<String, Object> streamFilter = new LinkedHashMap<>();
            streamFilter.put("type", "stream");
            streamFilter.put("id", streamId.trim());

            Map<String, Object> orFilter = new LinkedHashMap<>();
            orFilter.put("type", "or");
            orFilter.put("filters", List.of(streamFilter));

            querySpec.put("filter", orFilter);
        }

        querySpec.put("search_types", List.of(searchType));

        Map<String, Object> racine = new LinkedHashMap<>();
        racine.put("queries", List.of(querySpec));
        racine.put("parameters", List.of());

        return GraylogJsonParser.toJson(racine);
    }

    private static String formaterCorpsErreur(String corps, String secretAMasquer) {
        if (corps == null || corps.isBlank()) {
            return "<corps vide>";
        }
        String nettoye = corps.trim().replaceAll("\\s+", " ");
        if (secretAMasquer != null && !secretAMasquer.isEmpty()) {
            nettoye = nettoye.replace(secretAMasquer, "[REDACTED]");
            String basic = Base64.getEncoder()
                    .encodeToString((secretAMasquer + ":token").getBytes(StandardCharsets.UTF_8));
            nettoye = nettoye.replace(basic, "[REDACTED]");
        }
        if (nettoye.length() > LONGUEUR_MAX_DIAGNOSTIC_ERREUR) {
            return nettoye.substring(0, LONGUEUR_MAX_DIAGNOSTIC_ERREUR) + "...";
        }
        return nettoye;
    }

    static GraylogSearchPage extrairePageMessages(String json, int offset, int limit) {
        Map<String, Object> racine = GraylogJsonParser.parseObject(json);

        Object erreursGlobales = racine.get("errors");
        if (erreursGlobales instanceof List<?> listeErreurs && !listeErreurs.isEmpty()) {
            throw new GraylogException("Graylog a retourné des erreurs d'exécution de recherche.");
        }

        Map<String, Object> results = extraireObjetRequis(racine, "results");
        Map<String, Object> queryResult = extraireResultatRequete(results);

        Object erreursRequete = queryResult.get("errors");
        if (erreursRequete instanceof List<?> listeErreurs && !listeErreurs.isEmpty()) {
            throw new GraylogException("La requête Graylog a échoué.");
        }

        Map<String, Object> searchTypes = extraireObjetRequis(queryResult, "search_types");
        Map<String, Object> messagesBlock = extraireBlocMessages(searchTypes);

        Object messagesObj = messagesBlock.get("messages");
        if (!(messagesObj instanceof List<?> messagesBruts)) {
            throw new GraylogException("Champ 'messages' manquant ou invalide dans la réponse Graylog.");
        }

        List<GraylogMessageDto> messages = new ArrayList<>(messagesBruts.size());
        for (Object element : messagesBruts) {
            if (!(element instanceof Map<?, ?> enveloppe)) {
                throw new GraylogException("Entrée de message Graylog invalide.");
            }
            Object indexObj = enveloppe.get("index");
            String index = indexObj != null ? String.valueOf(indexObj) : null;

            Object innerObj = enveloppe.get("message");
            if (!(innerObj instanceof Map<?, ?> champsBruts)) {
                throw new GraylogException("Objet 'message' interne absent de l'entrée Graylog.");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> champs = (Map<String, Object>) champsBruts;
            GraylogMessageDto dto = mapperMessage(champs, index);
            if (dto != null) {
                messages.add(dto);
            }
        }

        long totalResults = messages.size();
        Object totalObj = messagesBlock.get("total_results");
        if (totalObj instanceof Number nombre) {
            totalResults = nombre.longValue();
        }

        return new GraylogSearchPage(messages, totalResults, offset, limit);
    }

    private static GraylogMessageDto mapperMessage(Map<String, Object> champs, String index) {
        String idGraylog = extraireTexte(champs.get("_id"));
        if (idGraylog == null || idGraylog.isBlank()) {
            return null;
        }

        String tsBrut = extraireTexte(champs.get("timestamp"));
        LocalDateTime timestamp = parserHorodatage(tsBrut);

        String source = extraireTexte(champs.get("source"));
        String message = extraireTexte(champs.get("message"));
        if (message == null) {
            message = extraireTexte(champs.get("full_message"));
        }

        String facility = extraireTexte(champs.get("facility"));
        if (facility == null) {
            facility = extraireTexte(champs.get("facility_num"));
        }

        Integer syslogLevel = parserEntier(champs.get("level"));
        NiveauLog severity = convertirSyslogVersNiveau(syslogLevel);

        String sourceIp = rechercherPremierChamp(champs, CLES_IP_SOURCE);
        if (sourceIp == null && message != null) {
            sourceIp = extraireParMotif(PATTERN_SSH_IP, message);
        }

        String username = rechercherPremierChamp(champs, CLES_NOM_UTILISATEUR);
        if (username == null && message != null) {
            username = extraireParMotif(PATTERN_SSH_USER, message);
            if (username == null) {
                username = extraireParMotif(PATTERN_SUDO_USER, message);
            }
        }

        Map<String, String> supplementaires = new HashMap<>();
        for (Map.Entry<String, Object> entree : champs.entrySet()) {
            String cle = entree.getKey();
            Object val = entree.getValue();
            if (cle != null && val != null && !CHAMPS_STANDARDS.contains(cle)) {
                supplementaires.put(cle, formaterValeur(val));
            }
        }

        return new GraylogMessageDto(
                idGraylog,
                index,
                timestamp,
                source,
                message,
                sourceIp,
                username,
                facility,
                syslogLevel,
                severity,
                supplementaires
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extraireObjetRequis(Map<String, Object> parent, String cle) {
        Object valeur = parent.get(cle);
        if (!(valeur instanceof Map<?, ?> map)) {
            throw new GraylogException("Champ JSON requis '" + cle + "' absent ou invalide dans la réponse Graylog.");
        }
        return (Map<String, Object>) map;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extraireResultatRequete(Map<String, Object> results) {
        Object direct = results.get(QUERY_ID);
        if (direct instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        for (Object val : results.values()) {
            if (val instanceof Map<?, ?> map) {
                return (Map<String, Object>) map;
            }
        }
        throw new GraylogException("Aucun résultat de requête présent dans la réponse Graylog.");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extraireBlocMessages(Map<String, Object> searchTypes) {
        Object direct = searchTypes.get(SEARCH_TYPE_ID);
        if (direct instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        for (Object val : searchTypes.values()) {
            if (val instanceof Map<?, ?> map) {
                return (Map<String, Object>) map;
            }
        }
        throw new GraylogException("Aucun bloc 'search_types' de messages dans la réponse Graylog.");
    }

    private static LocalDateTime parserHorodatage(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw new GraylogException("Horodatage manquant dans un message Graylog.");
        }
        String texte = valeur.trim();
        try {
            return LocalDateTime.ofInstant(Instant.parse(texte), ZoneOffset.UTC);
        } catch (DateTimeParseException e1) {
            try {
                return OffsetDateTime.parse(texte).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
            } catch (DateTimeParseException e2) {
                try {
                    return LocalDateTime.parse(texte.replace(' ', 'T'));
                } catch (DateTimeParseException e3) {
                    throw new GraylogException("Format d'horodatage Graylog invalide : " + texte, e3);
                }
            }
        }
    }

    private static Integer parserEntier(Object valeur) {
        if (valeur == null) {
            return null;
        }
        if (valeur instanceof Number n) {
            return n.intValue();
        }
        String texte = String.valueOf(valeur).trim();
        if (texte.isEmpty()) {
            return null;
        }
        try {
            return (int) Double.parseDouble(texte);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Syslog RFC 5424 : 0..2 -> CRITIQUE, 3 -> ERREUR, 4 -> AVERTISSEMENT, 5..6 -> INFORMATION, 7 -> DEBOGAGE
    static NiveauLog convertirSyslogVersNiveau(Integer syslogLevel) {
        if (syslogLevel == null) {
            return NiveauLog.INFORMATION;
        }
        if (syslogLevel <= 2) {
            return NiveauLog.CRITIQUE;
        }
        if (syslogLevel == 3) {
            return NiveauLog.ERREUR;
        }
        if (syslogLevel == 4) {
            return NiveauLog.AVERTISSEMENT;
        }
        if (syslogLevel <= 6) {
            return NiveauLog.INFORMATION;
        }
        return NiveauLog.DEBOGAGE;
    }

    private static String construireRequeteAvecNiveau(String requete, NiveauLog niveauMinimal) {
        String base = (requete == null || requete.isBlank()) ? "*" : requete.trim();
        if (niveauMinimal == null || niveauMinimal == NiveauLog.DEBOGAGE) {
            return base;
        }
        int syslogMax = switch (niveauMinimal) {
            case CRITIQUE -> 2;
            case ERREUR -> 3;
            case AVERTISSEMENT -> 4;
            case INFORMATION -> 6;
            case DEBOGAGE -> 7;
        };
        if ("*".equals(base)) {
            return "level:<=" + syslogMax;
        }
        return "(" + base + ") AND level:<=" + syslogMax;
    }

    private static String rechercherPremierChamp(Map<String, Object> champs, List<String> clesCandidates) {
        for (String cle : clesCandidates) {
            String val = extraireTexte(champs.get(cle));
            if (val != null && !val.isBlank()) {
                return val;
            }
        }
        return null;
    }

    private static String extraireParMotif(Pattern motif, String texte) {
        Matcher matcher = motif.matcher(texte);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private static String extraireTexte(Object valeur) {
        if (valeur == null) {
            return null;
        }
        String texte = String.valueOf(valeur).trim();
        return texte.isEmpty() ? null : texte;
    }

    private static String formaterValeur(Object valeur) {
        if (valeur instanceof List<?> liste) {
            return String.join(",", liste.stream().map(String::valueOf).toList());
        }
        return String.valueOf(valeur);
    }

    private static String echaperTermeLucene(String valeur) {
        return valeur.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // Force HTTP/1.1 pour éviter les en-têtes "Upgrade: h2c" sur HTTP en clair avec Grizzly/Jersey.
    private static HttpClient creerHttpClient(GraylogConfiguration config) {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(config.getConnectTimeoutMs()))
                .build();
    }
}
