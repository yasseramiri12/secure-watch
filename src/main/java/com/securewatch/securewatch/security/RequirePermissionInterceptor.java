package com.securewatch.securewatch.security;

import com.securewatch.securewatch.exception.AccesRefuseException;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.security.enterprise.SecurityContext;

import java.security.Principal;
import java.util.Arrays;
import java.util.Set;

@RequirePermission
@Interceptor
@Priority(Interceptor.Priority.APPLICATION)
public class RequirePermissionInterceptor {

    @Inject
    private SecurityContext securityContext;

    @Inject
    private PermissionCache permissionCache;

    @AroundInvoke
    public Object verifierPermission(InvocationContext context) throws Exception {
        Principal caller = securityContext.getCallerPrincipal();
        if (!(caller instanceof SecureWatchPrincipal principal)) {
            throw new NonAuthentifieException("Authentification requise.");
        }

        RequirePermission annotation = context.getMethod().getAnnotation(RequirePermission.class);
        if (annotation == null) {
            annotation = context.getTarget().getClass().getAnnotation(RequirePermission.class);
        }

        if (annotation != null && annotation.value().length > 0) {
            Set<String> permissions = permissionCache.obtenirPermissions(principal.getUtilisateurId());
            if (!permissions.containsAll(Arrays.asList(annotation.value()))) {
                throw new AccesRefuseException("Permission insuffisante.");
            }
        }

        return context.proceed();
    }
}
