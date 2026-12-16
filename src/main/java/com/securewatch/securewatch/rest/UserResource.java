package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.AttribuerRoleRequest;
import com.securewatch.securewatch.dto.ChangerMotDePasseRequest;
import com.securewatch.securewatch.dto.CreerUtilisateurRequest;
import com.securewatch.securewatch.dto.ModifierProfilRequest;
import com.securewatch.securewatch.dto.UtilisateurDto;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.security.SecureWatchPrincipal;
import com.securewatch.securewatch.service.UserService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Objects;

@Path("/utilisateurs")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {

    @Inject
    private UserService userService;

    @Inject
    private SecurityContext securityContext;

    @GET
    @RequirePermission(Permissions.USER_READ)
    public List<UtilisateurDto> lister() {
        return userService.consulterUtilisateurs();
    }

    @GET
    @Path("/{id}")
    @RequirePermission(Permissions.USER_READ)
    public UtilisateurDto consulter(@PathParam("id") Long id) {
        return userService.consulterUtilisateur(id);
    }

    @POST
    @RequirePermission(Permissions.USER_CREATE)
    public Response creer(CreerUtilisateurRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        Objects.requireNonNull(requete.motDePasse(), "Le mot de passe est obligatoire.");
        UtilisateurDto cree = userService.creerUtilisateur(
                requete.nomUtilisateur(),
                requete.email(),
                requete.nom(),
                requete.prenom(),
                requete.motDePasse().toCharArray(),
                requete.roles(),
                obtenirUtilisateurIdCourant());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @PUT
    @Path("/{id}/profil")
    @RequirePermission(Permissions.USER_UPDATE)
    public UtilisateurDto modifierProfil(@PathParam("id") Long id, ModifierProfilRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        return userService.modifierProfil(id, requete.nom(), requete.prenom(), requete.email());
    }

    @PUT
    @Path("/me/mot-de-passe")
    @RequirePermission
    public Response changerMotDePasse(ChangerMotDePasseRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        Objects.requireNonNull(requete.ancienMotDePasse(), "Le mot de passe actuel est obligatoire.");
        Objects.requireNonNull(requete.nouveauMotDePasse(), "Le nouveau mot de passe est obligatoire.");
        userService.changerMotDePasse(
                obtenirUtilisateurIdCourant(),
                requete.ancienMotDePasse().toCharArray(),
                requete.nouveauMotDePasse().toCharArray());
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/desactiver")
    @RequirePermission(Permissions.USER_UPDATE)
    public Response desactiver(@PathParam("id") Long id) {
        userService.desactiverUtilisateur(id, obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/activer")
    @RequirePermission(Permissions.USER_UPDATE)
    public Response activer(@PathParam("id") Long id) {
        userService.activerUtilisateur(id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/roles")
    @RequirePermission(Permissions.USER_ROLE_ASSIGN)
    public Response attribuerRole(@PathParam("id") Long id, AttribuerRoleRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        userService.attribuerRole(id, requete.codeRole(), obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{id}/roles/{codeRole}")
    @RequirePermission(Permissions.USER_ROLE_ASSIGN)
    public Response retirerRole(@PathParam("id") Long id, @PathParam("codeRole") String codeRole) {
        userService.retirerRole(id, codeRole, obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    private Long obtenirUtilisateurIdCourant() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return principal.getUtilisateurId();
        }
        throw new NonAuthentifieException("Authentification requise.");
    }
}
