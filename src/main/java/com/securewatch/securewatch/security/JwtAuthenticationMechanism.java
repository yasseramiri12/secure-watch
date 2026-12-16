package com.securewatch.securewatch.security;

import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.AuthenticationException;
import jakarta.security.enterprise.AuthenticationStatus;
import jakarta.security.enterprise.authentication.mechanism.http.HttpAuthenticationMechanism;
import jakarta.security.enterprise.authentication.mechanism.http.HttpMessageContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class JwtAuthenticationMechanism implements HttpAuthenticationMechanism {

    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String PREFIXE_BEARER = "Bearer ";

    @Inject
    private JwtService jwtService;

    @Inject
    private PermissionCache permissionCache;

    @Inject
    private UtilisateurRepository utilisateurRepository;

    @Override
    public AuthenticationStatus validateRequest(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpMessageContext httpMessageContext) throws AuthenticationException {

        String header = request.getHeader(HEADER_AUTHORIZATION);
        if (header == null || !header.startsWith(PREFIXE_BEARER)) {
            return httpMessageContext.doNothing();
        }

        String token = header.substring(PREFIXE_BEARER.length()).trim();
        Optional<JwtService.JwtClaims> optClaims = jwtService.validerToken(token);
        if (optClaims.isEmpty()) {
            return httpMessageContext.responseUnauthorized();
        }

        JwtService.JwtClaims claims = optClaims.get();
        Optional<Utilisateur> optUtilisateur = utilisateurRepository.trouverParId(claims.utilisateurId());
        if (optUtilisateur.isEmpty()) {
            return httpMessageContext.responseUnauthorized();
        }

        Utilisateur utilisateur = optUtilisateur.get();
        if (!utilisateur.isActif() || utilisateur.estVerrouille()) {
            return httpMessageContext.responseUnauthorized();
        }

        Set<String> permissions = permissionCache.obtenirPermissions(claims.utilisateurId());
        return httpMessageContext.notifyContainerAboutLogin(
                new SecureWatchPrincipal(claims.utilisateurId(), claims.nomUtilisateur()),
                permissions);
    }
}
