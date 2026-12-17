package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.RoleDto;
import com.securewatch.securewatch.dto.UtilisateurDto;
import com.securewatch.securewatch.entity.AttributionRole;
import com.securewatch.securewatch.entity.Permission;
import com.securewatch.securewatch.entity.Role;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.repository.AttributionRoleRepository;
import com.securewatch.securewatch.repository.PermissionRepository;
import com.securewatch.securewatch.repository.RoleRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import com.securewatch.securewatch.security.HachageMotDePasse;
import com.securewatch.securewatch.security.PermissionCache;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.PermissionsModifiees;
import jakarta.enterprise.event.Event;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserServiceTest {

    private InMemoryUtilisateurRepo utilisateurRepo;
    private InMemoryRoleRepo roleRepo;
    private InMemoryPermissionRepo permissionRepo;
    private InMemoryAttributionRoleRepo attributionRoleRepo;
    private PermissionCache permissionCache;
    private UserService userService;
    private Utilisateur admin;
    private Utilisateur analyst;
    private Role roleAnalyst;
    private Permission permSystemRead;
    private Permission permAlertRead;

    @BeforeEach
    void setUp() throws Exception {
        utilisateurRepo = new InMemoryUtilisateurRepo();
        roleRepo = new InMemoryRoleRepo();
        permissionRepo = new InMemoryPermissionRepo();
        attributionRoleRepo = new InMemoryAttributionRoleRepo();

        permSystemRead = new Permission(Permissions.SYSTEM_READ, "Lire systèmes", "SYSTEME");
        fixerId(permSystemRead, 1L);
        permAlertRead = new Permission(Permissions.ALERT_READ, "Lire alertes", "ALERTE");
        fixerId(permAlertRead, 2L);
        permissionRepo.add(permSystemRead);
        permissionRepo.add(permAlertRead);

        admin = new Utilisateur("admin", "HASH:AdminPass1234", "Admin", "Root", "admin@sw.local", true);
        fixerId(admin, 1L);
        analyst = new Utilisateur("analyst", "HASH:AnalystPass123", "Dupont", "Jean", "analyst@sw.local", true);
        fixerId(analyst, 2L);
        utilisateurRepo.enregistrer(admin);
        utilisateurRepo.enregistrer(analyst);

        roleAnalyst = new Role("SECURITY_ANALYST", "Analyste", "Analyste sécurité", false);
        fixerId(roleAnalyst, 10L);
        roleAnalyst.ajouterPermission(permSystemRead, admin);
        roleRepo.enregistrer(roleAnalyst);

        utilisateurRepo.setPermissions(1L, Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ, Permissions.ROLE_MANAGE));
        utilisateurRepo.setPermissions(2L, Set.of());

        permissionCache = new PermissionCache();
        injecter(permissionCache, "utilisateurRepository", utilisateurRepo);

        HachageMotDePasse hachage = new HachageMotDePasse() {
            @Override
            public String hacher(char[] motDePasse) {
                return "HASH:" + new String(motDePasse);
            }

            @Override
            public boolean verifier(char[] motDePasse, String hachageStocke) {
                return hachageStocke.equals("HASH:" + new String(motDePasse));
            }
        };

        @SuppressWarnings("unchecked")
        Event<PermissionsModifiees> eventBus = (Event<PermissionsModifiees>) Proxy.newProxyInstance(
                Event.class.getClassLoader(),
                new Class<?>[]{Event.class},
                (proxy, method, args) -> {
                    if ("fire".equals(method.getName()) && args != null && args.length == 1
                            && args[0] instanceof PermissionsModifiees event) {
                        permissionCache.surPermissionsModifiees(event);
                    }
                    return null;
                });

        userService = new UserService();
        injecter(userService, "utilisateurRepository", utilisateurRepo);
        injecter(userService, "roleRepository", roleRepo);
        injecter(userService, "permissionRepository", permissionRepo);
        injecter(userService, "attributionRoleRepository", attributionRoleRepo);
        injecter(userService, "hachageMotDePasse", hachage);
        injecter(userService, "permissionsModifieesEvent", eventBus);
    }

    @Test
    void shouldLockAccountFor15MinutesAfter5FailedLoginsAndUnlockAfterExpiration() throws Exception {
        for (int i = 1; i <= 4; i++) {
            Optional<UtilisateurDto> res = userService.authentifier("analyst", "WrongPass12345".toCharArray());
            assertTrue(res.isEmpty());
            assertFalse(analyst.estVerrouille());
            assertEquals(i, analyst.getTentativesEchec());
        }

        // 5th failed attempt triggers 15-minute lockout and resets tentativesEchec
        LocalDateTime avantVerrou = LocalDateTime.now();
        Optional<UtilisateurDto> lockedRes = userService.authentifier("analyst", "WrongPass12345".toCharArray());
        assertTrue(lockedRes.isEmpty());
        assertTrue(analyst.estVerrouille());
        assertEquals(0, analyst.getTentativesEchec());
        assertNotNull(analyst.getVerrouilleJusqua());

        long minutesRestantes = Duration.between(avantVerrou, analyst.getVerrouilleJusqua()).toMinutes();
        assertTrue(minutesRestantes >= 14 && minutesRestantes <= 15);

        // Even with the right password while locked, authentication is rejected
        assertTrue(userService.authentifier("analyst", "AnalystPass123".toCharArray()).isEmpty());

        // Simulate lockout expiration
        Field verrouField = Utilisateur.class.getDeclaredField("verrouilleJusqua");
        verrouField.setAccessible(true);
        verrouField.set(analyst, LocalDateTime.now().minusSeconds(1));
        assertFalse(analyst.estVerrouille());

        Optional<UtilisateurDto> success = userService.authentifier("analyst", "AnalystPass123".toCharArray());
        assertTrue(success.isPresent());
        assertNull(analyst.getVerrouilleJusqua());
        assertNotNull(analyst.getDerniereConnexion());
    }

    @Test
    void shouldAssignAndRemoveRolesAndInvalidatePermissionCache() {
        // Warm cache for analyst (initially empty)
        assertTrue(permissionCache.obtenirPermissions(2L).isEmpty());
        assertEquals(1, utilisateurRepo.lookupsForUser2.get());

        // Assign role -> updates DB permissions and invalidates cache for user 2
        utilisateurRepo.setPermissions(2L, Set.of(Permissions.SYSTEM_READ));
        userService.attribuerRole(2L, "SECURITY_ANALYST", 1L);

        assertTrue(attributionRoleRepo.existe(2L, 10L));
        Set<String> permsApresAjout = permissionCache.obtenirPermissions(2L);
        assertEquals(Set.of(Permissions.SYSTEM_READ), permsApresAjout);
        assertEquals(2, utilisateurRepo.lookupsForUser2.get());

        // Modify role permissions -> invalidates cache globally (utilisateurId = null)
        utilisateurRepo.setPermissions(2L, Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ));
        RoleDto roleModifie = userService.definirPermissions(
                10L, Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ), 1L);
        assertEquals(List.of(Permissions.ALERT_READ, Permissions.SYSTEM_READ), roleModifie.permissions());
        assertEquals(Set.of(Permissions.SYSTEM_READ, Permissions.ALERT_READ),
                permissionCache.obtenirPermissions(2L));
        assertEquals(3, utilisateurRepo.lookupsForUser2.get());

        // Remove role -> invalidates cache for user 2 again
        utilisateurRepo.setPermissions(2L, Set.of());
        userService.retirerRole(2L, "SECURITY_ANALYST", 1L);
        assertFalse(attributionRoleRepo.existe(2L, 10L));
        assertTrue(permissionCache.obtenirPermissions(2L).isEmpty());
        assertEquals(4, utilisateurRepo.lookupsForUser2.get());
    }

    private static void fixerId(Object entite, Long id) throws ReflectiveOperationException {
        Field champ = entite.getClass().getDeclaredField("id");
        champ.setAccessible(true);
        champ.set(entite, id);
    }

    private static void injecter(Object cible, String nomChamp, Object valeur) throws ReflectiveOperationException {
        Field champ = cible.getClass().getDeclaredField(nomChamp);
        champ.setAccessible(true);
        champ.set(cible, valeur);
    }

    private static final class InMemoryUtilisateurRepo extends UtilisateurRepository {
        private final Map<Long, Utilisateur> byId = new HashMap<>();
        private final Map<Long, Set<String>> permsByUser = new HashMap<>();
        final AtomicInteger lookupsForUser2 = new AtomicInteger(0);

        void setPermissions(Long userId, Set<String> perms) {
            permsByUser.put(userId, perms);
        }

        @Override
        public Utilisateur enregistrer(Utilisateur utilisateur) {
            byId.put(utilisateur.getId(), utilisateur);
            return utilisateur;
        }

        @Override
        public Optional<Utilisateur> trouverParId(Long id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Utilisateur> trouverParNomUtilisateur(String nomUtilisateur) {
            String norm = nomUtilisateur.trim().toLowerCase(Locale.ROOT);
            return byId.values().stream()
                    .filter(u -> u.getNomUtilisateur().equals(norm))
                    .findFirst();
        }

        @Override
        public List<Role> trouverRoles(Long utilisateurId) {
            return List.of();
        }

        @Override
        public List<String> trouverCodesPermissions(Long utilisateurId) {
            if (Long.valueOf(2L).equals(utilisateurId)) {
                lookupsForUser2.incrementAndGet();
            }
            return new ArrayList<>(permsByUser.getOrDefault(utilisateurId, Set.of()));
        }
    }

    private static final class InMemoryRoleRepo extends RoleRepository {
        private final Map<Long, Role> byId = new HashMap<>();

        @Override
        public Role enregistrer(Role role) {
            byId.put(role.getId(), role);
            return role;
        }

        @Override
        public Optional<Role> trouverParId(Long id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Role> trouverAvecPermissionsParId(Long id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Role> trouverParCode(String code) {
            return byId.values().stream().filter(r -> r.getCode().equals(code)).findFirst();
        }
    }

    private static final class InMemoryPermissionRepo extends PermissionRepository {
        private final Map<String, Permission> byCode = new HashMap<>();

        void add(Permission p) {
            byCode.put(p.getCode(), p);
        }

        @Override
        public List<Permission> trouverParCodes(Collection<String> codes) {
            return codes.stream().map(byCode::get).filter(java.util.Objects::nonNull).toList();
        }
    }

    private static final class InMemoryAttributionRoleRepo extends AttributionRoleRepository {
        private final Set<String> liens = new HashSet<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public boolean existe(Long utilisateurId, Long roleId) {
            return liens.contains(utilisateurId + ":" + roleId);
        }

        @Override
        public Optional<AttributionRole> trouver(Long utilisateurId, Long roleId) {
            if (!existe(utilisateurId, roleId)) {
                return Optional.empty();
            }
            return Optional.of(new AttributionRole(
                    new Role("TMP", "Tmp", null, false),
                    new Utilisateur("tmp", "h", "N", "P", "t@sw.local", true),
                    null));
        }

        @Override
        public AttributionRole enregistrer(AttributionRole attribution) {
            liens.add(attribution.getUtilisateur().getId() + ":" + attribution.getRole().getId());
            seq.incrementAndGet();
            return attribution;
        }

        @Override
        public boolean supprimer(Long utilisateurId, Long roleId) {
            return liens.remove(utilisateurId + ":" + roleId);
        }
    }
}
