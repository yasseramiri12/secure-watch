package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.AttributionPermission;
import com.securewatch.securewatch.entity.AttributionRole;
import com.securewatch.securewatch.entity.Role;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Subgraph;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryJpqlComplianceTest {

    // Détecte un JOIN FETCH suivi d'un alias non mot-clé JPQL (WHERE, ORDER, JOIN, LEFT, INNER, GROUP, HAVING)
    private static final Pattern PATTERN_ALIASED_FETCH_JOIN = Pattern.compile(
            "(?i)\\bJOIN\\s+FETCH\\s+[a-zA-Z_][a-zA-Z0-9_.]*\\s+(?!WHERE\\b|ORDER\\b|JOIN\\b|LEFT\\b|INNER\\b|GROUP\\b|HAVING\\b)[a-zA-Z_][a-zA-Z0-9_]*");

    @Test
    void noRepositoryShouldContainAliasedFetchJoin() throws IOException {
        Path repoDir = Path.of("src/main/java/com/securewatch/securewatch/repository");
        assertTrue(Files.isDirectory(repoDir));

        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.list(repoDir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String content = Files.readString(file);
                Matcher matcher = PATTERN_ALIASED_FETCH_JOIN.matcher(content);
                while (matcher.find()) {
                    violations.add(file.getFileName() + ": " + matcher.group());
                }
            }
        }
        assertTrue(violations.isEmpty(), "JOIN FETCH avec alias détecté : " + violations);
    }

    @Test
    @SuppressWarnings("unchecked")
    void roleRepositoryShouldLoadPermissionsViaEntityGraphWithoutAliasedFetchJoin() throws ReflectiveOperationException {
        List<String> executedJpql = new ArrayList<>();
        Map<String, Object> hints = new HashMap<>();
        Map<String, Object> params = new HashMap<>();
        List<String> subgraphAttributes = new ArrayList<>();
        List<String> graphSubgraphs = new ArrayList<>();
        Role role = new Role("ADMIN", "Administrateur", "Desc", true);

        Subgraph<AttributionPermission> subgraphProxy = (Subgraph<AttributionPermission>) Proxy.newProxyInstance(
                Subgraph.class.getClassLoader(),
                new Class<?>[]{Subgraph.class},
                (proxy, method, args) -> {
                    if ("addAttributeNodes".equals(method.getName()) && args != null && args.length == 1) {
                        for (String attr : (String[]) args[0]) {
                            subgraphAttributes.add(attr);
                        }
                    }
                    return null;
                });

        EntityGraph<Role> graphProxy = (EntityGraph<Role>) Proxy.newProxyInstance(
                EntityGraph.class.getClassLoader(),
                new Class<?>[]{EntityGraph.class},
                (proxy, method, args) -> {
                    if ("addSubgraph".equals(method.getName()) && args != null) {
                        graphSubgraphs.add(String.valueOf(args[0]));
                        return subgraphProxy;
                    }
                    return null;
                });

        TypedQuery<Role> queryProxy = (TypedQuery<Role>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        params.put(String.valueOf(args[0]), args[1]);
                        yield proxy;
                    }
                    case "setHint" -> {
                        hints.put(String.valueOf(args[0]), args[1]);
                        yield proxy;
                    }
                    case "getResultList" -> List.of(role);
                    default -> null;
                });

        EntityManager emProxy = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createEntityGraph" -> graphProxy;
                    case "createQuery" -> {
                        executedJpql.add(String.valueOf(args[0]));
                        yield queryProxy;
                    }
                    default -> null;
                });

        RoleRepository repo = new RoleRepository();
        injectEntityManager(repo, emProxy);

        Optional<Role> result = repo.trouverAvecPermissionsParId(42L);
        assertTrue(result.isPresent());
        assertSame(role, result.get());
        assertEquals(1, executedJpql.size());
        assertEquals("SELECT r FROM Role r WHERE r.id = :id", executedJpql.get(0));
        assertFalse(PATTERN_ALIASED_FETCH_JOIN.matcher(executedJpql.get(0)).find());
        assertEquals(42L, params.get("id"));
        assertSame(graphProxy, hints.get("jakarta.persistence.loadgraph"));
        assertEquals(List.of("attributionPermissions"), graphSubgraphs);
        assertEquals(List.of("permission"), subgraphAttributes);
    }

    @Test
    @SuppressWarnings("unchecked")
    void attributionRoleRepositoryShouldUseUnaliasedFetchJoin() throws ReflectiveOperationException {
        List<String> executedJpql = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();

        TypedQuery<AttributionRole> queryProxy = (TypedQuery<AttributionRole>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        params.put(String.valueOf(args[0]), args[1]);
                        yield proxy;
                    }
                    case "getResultList" -> List.of();
                    default -> null;
                });

        EntityManager emProxy = (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    if ("createQuery".equals(method.getName())) {
                        executedJpql.add(String.valueOf(args[0]));
                        return queryProxy;
                    }
                    return null;
                });

        AttributionRoleRepository repo = new AttributionRoleRepository();
        injectEntityManager(repo, emProxy);

        List<AttributionRole> list = repo.trouverParUtilisateur(7L);
        assertTrue(list.isEmpty());
        assertEquals(1, executedJpql.size());
        assertEquals(
                "SELECT ar FROM AttributionRole ar JOIN FETCH ar.role WHERE ar.utilisateur.id = :utilisateurId ORDER BY ar.role.code",
                executedJpql.get(0));
        assertFalse(PATTERN_ALIASED_FETCH_JOIN.matcher(executedJpql.get(0)).find());
        assertEquals(7L, params.get("utilisateurId"));
    }

    private static void injectEntityManager(Object repository, EntityManager em) throws ReflectiveOperationException {
        Field field = repository.getClass().getDeclaredField("entityManager");
        field.setAccessible(true);
        field.set(repository, em);
    }
}
