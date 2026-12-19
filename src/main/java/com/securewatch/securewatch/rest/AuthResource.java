package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.ConnexionRequest;
import com.securewatch.securewatch.dto.ConnexionResponse;
import com.securewatch.securewatch.dto.ErreurDto;
import com.securewatch.securewatch.dto.UtilisateurDto;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.security.JwtService;
import com.securewatch.securewatch.security.PermissionCache;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.security.SecureWatchPrincipal;
import com.securewatch.securewatch.service.UserService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Path("/auth")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    private UserService userService;

    @Inject
    private JwtService jwtService;

    @Inject
    private SecurityContext securityContext;

    @Inject
    private PermissionCache permissionCache;

    @POST
    @Path("/login")
    public Response connecter(ConnexionRequest requete) {
        if (requete == null || requete.nomUtilisateur() == null || requete.motDePasse() == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErreurDto(400, "Identifiants obligatoires.", LocalDateTime.now()))
                    .build();
        }

        char[] motDePasse = requete.motDePasse().toCharArray();
        Optional<UtilisateurDto> optUtilisateur = userService.authentifier(
                requete.nomUtilisateur(), motDePasse);

        if (optUtilisateur.isEmpty()) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErreurDto(401, "Identifiants invalides ou compte indisponible.", LocalDateTime.now()))
                    .build();
        }

        UtilisateurDto utilisateur = optUtilisateur.get();
        String token = jwtService.genererToken(utilisateur.id(), utilisateur.nomUtilisateur());
        return Response.ok(new ConnexionResponse(
                token,
                "Bearer",
                jwtService.getDureeValiditeSecondes(),
                utilisateur)).build();
    }

    @GET
    @Path("/me")
    @RequirePermission
    public UtilisateurDto profilCourant() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return userService.consulterUtilisateur(principal.getUtilisateurId());
        }
        throw new NonAuthentifieException("Authentification requise.");
    }

    @GET
    @Path("/me/permissions")
    @RequirePermission
    public List<String> permissionsCourantes() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return permissionCache.obtenirPermissions(principal.getUtilisateurId())
                    .stream()
                    .sorted()
                    .toList();
        }
        throw new NonAuthentifieException("Authentification requise.");
    }
}
