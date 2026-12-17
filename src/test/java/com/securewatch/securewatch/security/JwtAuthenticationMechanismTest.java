package com.securewatch.securewatch.security;

import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import jakarta.security.enterprise.AuthenticationException;
import jakarta.security.enterprise.AuthenticationStatus;
import jakarta.security.enterprise.authentication.mechanism.http.HttpMessageContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class JwtAuthenticationMechanismTest {

    private JwtService jwtService;
    private InMemoryUtilisateurRepository utilisateurRepository;
    private PermissionCache permissionCache;
    private JwtAuthenticationMechanism mechanism;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        jwtService = new JwtService();
        jwtService.initialiser();

        utilisateurRepository = new InMemoryUtilisateurRepository();
        permissionCache = new PermissionCache() {
            @Override
            public Set<String> obtenirPermissions(Long utilisateurId) {
                return Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ);
            }
        };

        mechanism = new JwtAuthenticationMechanism();
        injecter(mechanism, "jwtService", jwtService);
        injecter(mechanism, "utilisateurRepository", utilisateurRepository);
        injecter(mechanism, "permissionCache", permissionCache);
    }

    @Test
    void shouldDoNothingWhenAuthorizationHeaderIsMissing() throws AuthenticationException {
        HttpServletRequest request = creerRequete(null);
        HttpServletResponse response = creerReponse();
        ContextCapture capture = new ContextCapture();

        AuthenticationStatus status = mechanism.validateRequest(request, response, capture.proxy());

        assertEquals(AuthenticationStatus.NOT_DONE, status);
    }

    @Test
    void shouldReturnUnauthorizedWhenTokenIsInvalidOrExpired() throws Exception {
        HttpServletRequest invalidRequest = creerRequete("Bearer invalid.jwt.token");
        ContextCapture invalidCapture = new ContextCapture();
        assertEquals(
                AuthenticationStatus.SEND_FAILURE,
                mechanism.validateRequest(invalidRequest, creerReponse(), invalidCapture.proxy()));

        String tokenExpire = genererTokenExpire(1L, "admin");
        HttpServletRequest expiredRequest = creerRequete("Bearer " + tokenExpire);
        ContextCapture expiredCapture = new ContextCapture();
        assertEquals(
                AuthenticationStatus.SEND_FAILURE,
                mechanism.validateRequest(expiredRequest, creerReponse(), expiredCapture.proxy()));
    }

    @Test
    void shouldReturnUnauthorizedWhenUserIsAbsentInactiveOrLocked() throws AuthenticationException {
        String tokenAbsent = jwtService.genererToken(999L, "inconnu");
        ContextCapture captureAbsent = new ContextCapture();
        assertEquals(
                AuthenticationStatus.SEND_FAILURE,
                mechanism.validateRequest(creerRequete("Bearer " + tokenAbsent), creerReponse(), captureAbsent.proxy()));

        Utilisateur inactif = new Utilisateur("inactif", "hash", "Nom", "Prenom", "inactif@sw.local", false);
        fixerId(inactif, 10L);
        utilisateurRepository.ajouter(10L, inactif);

        String tokenInactif = jwtService.genererToken(10L, "inactif");
        ContextCapture captureInactif = new ContextCapture();
        assertEquals(
                AuthenticationStatus.SEND_FAILURE,
                mechanism.validateRequest(creerRequete("Bearer " + tokenInactif), creerReponse(), captureInactif.proxy()));

        Utilisateur verrouille = new Utilisateur("verrouille", "hash", "Nom", "Prenom", "lock@sw.local", true);
        fixerId(verrouille, 11L);
        verrouille.enregistrerEchecConnexion(1, Duration.ofMinutes(15));
        utilisateurRepository.ajouter(11L, verrouille);

        String tokenVerrouille = jwtService.genererToken(11L, "verrouille");
        ContextCapture captureVerrouille = new ContextCapture();
        assertEquals(
                AuthenticationStatus.SEND_FAILURE,
                mechanism.validateRequest(creerRequete("Bearer " + tokenVerrouille), creerReponse(), captureVerrouille.proxy()));
    }

    @Test
    void shouldNotifyContainerAboutLoginWithSecureWatchPrincipalAndPermissions() throws AuthenticationException {
        Utilisateur admin = new Utilisateur("admin", "hash", "Admin", "SecureWatch", "admin@sw.local", true);
        fixerId(admin, 1L);
        utilisateurRepository.ajouter(1L, admin);

        String token = jwtService.genererToken(1L, "admin");
        ContextCapture capture = new ContextCapture();

        AuthenticationStatus status = mechanism.validateRequest(
                creerRequete("Bearer " + token), creerReponse(), capture.proxy());

        assertEquals(AuthenticationStatus.SUCCESS, status);
        Principal principal = capture.principalNotifie.get();
        assertNotNull(principal);
        SecureWatchPrincipal swPrincipal = assertInstanceOf(SecureWatchPrincipal.class, principal);
        assertEquals(1L, swPrincipal.getUtilisateurId());
        assertEquals("admin", swPrincipal.getName());
        assertEquals(Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ), capture.groupesNotifies.get());
    }

    private String genererTokenExpire(Long utilisateurId, String nomUtilisateur) throws ReflectiveOperationException {
        long expire = Instant.now().minusSeconds(60).getEpochSecond();
        String headerB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payloadJson = "{\"sub\":\"" + utilisateurId
                + "\",\"username\":\"" + nomUtilisateur
                + "\",\"iat\":" + (expire - 300)
                + ",\"exp\":" + expire + "}";
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String contenu = headerB64 + "." + payloadB64;

        Method signer = JwtService.class.getDeclaredMethod("signer", String.class);
        signer.setAccessible(true);
        String signatureB64 = (String) signer.invoke(jwtService, contenu);
        return contenu + "." + signatureB64;
    }

    private static HttpServletRequest creerRequete(String authHeader) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getHeader".equals(method.getName()) && args != null && "Authorization".equals(args[0])) {
                        return authHeader;
                    }
                    return null;
                });
    }

    private static HttpServletResponse creerReponse() {
        return (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(),
                new Class<?>[]{HttpServletResponse.class},
                (proxy, method, args) -> null);
    }

    private static void injecter(Object cible, String nomChamp, Object valeur) throws ReflectiveOperationException {
        Field champ = cible.getClass().getDeclaredField(nomChamp);
        champ.setAccessible(true);
        champ.set(cible, valeur);
    }

    private static void fixerId(Utilisateur u, Long id) {
        try {
            Field champ = Utilisateur.class.getDeclaredField("id");
            champ.setAccessible(true);
            champ.set(u, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class InMemoryUtilisateurRepository extends UtilisateurRepository {
        private final java.util.Map<Long, Utilisateur> store = new java.util.HashMap<>();

        void ajouter(Long id, Utilisateur utilisateur) {
            store.put(id, utilisateur);
        }

        @Override
        public Optional<Utilisateur> trouverParId(Long id) {
            return Optional.ofNullable(store.get(id));
        }
    }

    private static final class ContextCapture {
        private final AtomicReference<Principal> principalNotifie = new AtomicReference<>();
        private final AtomicReference<Set<String>> groupesNotifies = new AtomicReference<>();

        @SuppressWarnings("unchecked")
        HttpMessageContext proxy() {
            return (HttpMessageContext) Proxy.newProxyInstance(
                    HttpMessageContext.class.getClassLoader(),
                    new Class<?>[]{HttpMessageContext.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "doNothing" -> AuthenticationStatus.NOT_DONE;
                        case "responseUnauthorized" -> AuthenticationStatus.SEND_FAILURE;
                        case "notifyContainerAboutLogin" -> {
                            principalNotifie.set((Principal) args[0]);
                            groupesNotifies.set((Set<String>) args[1]);
                            yield AuthenticationStatus.SUCCESS;
                        }
                        default -> null;
                    });
        }
    }
}
