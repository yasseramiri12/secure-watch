package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.CreerRoleRequest;
import com.securewatch.securewatch.dto.DefinirPermissionsRequest;
import com.securewatch.securewatch.dto.ModifierRoleRequest;
import com.securewatch.securewatch.dto.RoleDto;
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

@Path("/roles")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class RoleResource {

    @Inject
    private UserService userService;

    @Inject
    private SecurityContext securityContext;

    @GET
    @RequirePermission(Permissions.ROLE_READ)
    public List<RoleDto> lister() {
        return userService.consulterRoles();
    }

    @POST
    @RequirePermission(Permissions.ROLE_MANAGE)
    public Response creer(CreerRoleRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        RoleDto cree = userService.creerRole(
                requete.code(),
                requete.libelle(),
                requete.description(),
                obtenirUtilisateurIdCourant());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @PUT
    @Path("/{id}")
    @RequirePermission(Permissions.ROLE_MANAGE)
    public RoleDto modifier(@PathParam("id") Long id, ModifierRoleRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        return userService.modifierRole(id, requete.libelle(), requete.description());
    }

    @DELETE
    @Path("/{id}")
    @RequirePermission(Permissions.ROLE_MANAGE)
    public Response supprimer(@PathParam("id") Long id) {
        userService.supprimerRole(id);
        return Response.noContent().build();
    }

    @PUT
    @Path("/{id}/permissions")
    @RequirePermission(Permissions.ROLE_MANAGE)
    public RoleDto definirPermissions(@PathParam("id") Long id, DefinirPermissionsRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        return userService.definirPermissions(id, requete.permissions(), obtenirUtilisateurIdCourant());
    }

    private Long obtenirUtilisateurIdCourant() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return principal.getUtilisateurId();
        }
        throw new NonAuthentifieException("Authentification requise.");
    }
}
