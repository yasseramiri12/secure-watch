package com.securewatch.securewatch.security;

import com.securewatch.securewatch.exception.AccesRefuseException;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.rest.SystemeResource;
import jakarta.interceptor.InvocationContext;
import jakarta.security.enterprise.SecurityContext;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequirePermissionInterceptorTest {

    @Test
    void shouldThrowNonAuthentifieWhenCallerIsMissing() throws Exception {
        RequirePermissionInterceptor interceptor = creerInterceptor(null, Set.of());
        InvocationContext ctx = creerInvocationContext(
                new SystemeResource(),
                SystemeResource.class.getMethod("lister"),
                "OK");

        NonAuthentifieException ex = assertThrows(
                NonAuthentifieException.class, () -> interceptor.verifierPermission(ctx));
        assertNotNull(ex.getMessage());
    }

    @Test
    void shouldThrowAccesRefuseWhenPermissionIsMissing() throws Exception {
        RequirePermissionInterceptor interceptor = creerInterceptor(
                new SecureWatchPrincipal(1L, "viewer"),
                Set.of(Permissions.ALERT_READ));
        InvocationContext ctx = creerInvocationContext(
                new SystemeResource(),
                SystemeResource.class.getMethod("lister"),
                "OK");

        AccesRefuseException ex = assertThrows(
                AccesRefuseException.class, () -> interceptor.verifierPermission(ctx));
        assertNotNull(ex.getMessage());
    }

    @Test
    void shouldAllowAccessWhenRequiredPermissionIsPresent() throws Exception {
        RequirePermissionInterceptor interceptor = creerInterceptor(
                new SecureWatchPrincipal(1L, "admin"),
                Set.of(Permissions.SYSTEM_READ));
        InvocationContext ctx = creerInvocationContext(
                new SystemeResource(),
                SystemeResource.class.getMethod("lister"),
                "SYSTEMES_OK");

        Object result = interceptor.verifierPermission(ctx);
        assertEquals("SYSTEMES_OK", result);
    }

    private static RequirePermissionInterceptor creerInterceptor(Principal principal, Set<String> permissions)
            throws ReflectiveOperationException {
        SecurityContext securityContext = (SecurityContext) Proxy.newProxyInstance(
                SecurityContext.class.getClassLoader(),
                new Class<?>[]{SecurityContext.class},
                (proxy, method, args) -> "getCallerPrincipal".equals(method.getName()) ? principal : null);

        PermissionCache permissionCache = new PermissionCache() {
            @Override
            public Set<String> obtenirPermissions(Long utilisateurId) {
                return permissions;
            }
        };

        RequirePermissionInterceptor interceptor = new RequirePermissionInterceptor();
        injecter(interceptor, "securityContext", securityContext);
        injecter(interceptor, "permissionCache", permissionCache);
        return interceptor;
    }

    private static InvocationContext creerInvocationContext(Object target, Method targetMethod, Object returnValue) {
        return (InvocationContext) Proxy.newProxyInstance(
                InvocationContext.class.getClassLoader(),
                new Class<?>[]{InvocationContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getTarget" -> target;
                    case "getMethod" -> targetMethod;
                    case "proceed" -> returnValue;
                    default -> null;
                });
    }

    private static void injecter(Object cible, String nomChamp, Object valeur) throws ReflectiveOperationException {
        Field champ = cible.getClass().getDeclaredField(nomChamp);
        champ.setAccessible(true);
        champ.set(cible, valeur);
    }
}
