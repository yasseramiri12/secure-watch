package com.securewatch.securewatch.security;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
public class JwtService {

    private static final Logger LOGGER = Logger.getLogger(JwtService.class.getName());
    private static final String ENV_JWT_SECRET = "SECUREWATCH_JWT_SECRET";
    private static final String ALGO_HMAC = "HmacSHA256";
    private static final long DUREE_VALIDITE_SECONDES = Duration.ofHours(8).toSeconds();
    private static final String HEADER_B64 = Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private static final Pattern PATTERN_SUB = Pattern.compile("\"sub\"\\s*:\\s*\"(\\d+)\"");
    private static final Pattern PATTERN_USERNAME = Pattern.compile("\"username\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PATTERN_EXP = Pattern.compile("\"exp\"\\s*:\\s*(\\d+)");

    private byte[] cleSecrete;

    public record JwtClaims(Long utilisateurId, String nomUtilisateur) {}

    @PostConstruct
    public void initialiser() {
        String secret = System.getenv(ENV_JWT_SECRET);
        if (secret != null && secret.getBytes(StandardCharsets.UTF_8).length >= 32) {
            this.cleSecrete = secret.getBytes(StandardCharsets.UTF_8);
        } else {
            LOGGER.warning("Variable SECUREWATCH_JWT_SECRET absente ou < 32 octets : clé éphémère générée.");
            byte[] aleatoire = new byte[32];
            new SecureRandom().nextBytes(aleatoire);
            this.cleSecrete = aleatoire;
        }
    }

    public long getDureeValiditeSecondes() {
        return DUREE_VALIDITE_SECONDES;
    }

    public String genererToken(Long utilisateurId, String nomUtilisateur) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(nomUtilisateur, "Le nom d'utilisateur est obligatoire.");

        long maintenant = Instant.now().getEpochSecond();
        long expiration = maintenant + DUREE_VALIDITE_SECONDES;

        String payloadJson = "{\"sub\":\"" + utilisateurId
                + "\",\"username\":\"" + echapperJson(nomUtilisateur)
                + "\",\"iat\":" + maintenant
                + ",\"exp\":" + expiration + "}";

        String payloadB64 = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));

        String contenu = HEADER_B64 + "." + payloadB64;
        String signatureB64 = signer(contenu);
        return contenu + "." + signatureB64;
    }

    public Optional<JwtClaims> validerToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parties = token.split("\\.");
        if (parties.length != 3 || !HEADER_B64.equals(parties[0])) {
            return Optional.empty();
        }

        String contenu = parties[0] + "." + parties[1];
        byte[] signatureAttendue = Base64.getUrlDecoder().decode(signer(contenu));
        byte[] signatureRecue;
        try {
            signatureRecue = Base64.getUrlDecoder().decode(parties[2]);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        if (!MessageDigest.isEqual(signatureAttendue, signatureRecue)) {
            return Optional.empty();
        }

        try {
            String payloadJson = new String(
                    Base64.getUrlDecoder().decode(parties[1]), StandardCharsets.UTF_8);

            Matcher matcherExp = PATTERN_EXP.matcher(payloadJson);
            Matcher matcherSub = PATTERN_SUB.matcher(payloadJson);
            Matcher matcherUser = PATTERN_USERNAME.matcher(payloadJson);

            if (!matcherExp.find() || !matcherSub.find() || !matcherUser.find()) {
                return Optional.empty();
            }

            long exp = Long.parseLong(matcherExp.group(1));
            if (exp <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }

            Long utilisateurId = Long.parseLong(matcherSub.group(1));
            String nomUtilisateur = matcherUser.group(1);
            return Optional.of(new JwtClaims(utilisateurId, nomUtilisateur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String signer(String contenu) {
        try {
            Mac mac = Mac.getInstance(ALGO_HMAC);
            mac.init(new SecretKeySpec(cleSecrete, ALGO_HMAC));
            byte[] signature = mac.doFinal(contenu.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Erreur de signature JWT.", e);
        }
    }

    private static String echapperJson(String valeur) {
        return valeur.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
