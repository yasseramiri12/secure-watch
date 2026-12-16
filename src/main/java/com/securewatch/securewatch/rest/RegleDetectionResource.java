package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.RegleDetectionDto;
import com.securewatch.securewatch.dto.RegleDetectionRequest;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.security.SecureWatchPrincipal;
import com.securewatch.securewatch.service.DetectionEngine;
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

@Path("/regles")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class RegleDetectionResource {

    @Inject
    private DetectionEngine detectionEngine;

    @Inject
    private SecurityContext securityContext;

    @GET
    @RequirePermission(Permissions.RULE_READ)
    public List<RegleDetectionDto> lister() {
        return detectionEngine.consulterRegles();
    }

    @GET
    @Path("/{id}")
    @RequirePermission(Permissions.RULE_READ)
    public RegleDetectionDto consulter(@PathParam("id") Long id) {
        return detectionEngine.consulterRegle(id);
    }

    @POST
    @RequirePermission(Permissions.RULE_CREATE)
    public Response creer(RegleDetectionRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        RegleDetectionDto cree = detectionEngine.creerRegle(
                requete.nom(),
                requete.description(),
                requete.critere(),
                requete.seuil(),
                requete.fenetreSecondes(),
                requete.niveauMinimal(),
                requete.severiteAlerte(),
                requete.active(),
                obtenirUtilisateurIdCourant());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @PUT
    @Path("/{id}")
    @RequirePermission(Permissions.RULE_UPDATE)
    public RegleDetectionDto modifier(@PathParam("id") Long id, RegleDetectionRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        return detectionEngine.modifierRegle(
                id,
                requete.nom(),
                requete.description(),
                requete.critere(),
                requete.seuil(),
                requete.fenetreSecondes(),
                requete.niveauMinimal(),
                requete.severiteAlerte());
    }

    @POST
    @Path("/{id}/activer")
    @RequirePermission(Permissions.RULE_UPDATE)
    public Response activer(@PathParam("id") Long id) {
        detectionEngine.activerRegle(id);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/desactiver")
    @RequirePermission(Permissions.RULE_UPDATE)
    public Response desactiver(@PathParam("id") Long id) {
        detectionEngine.desactiverRegle(id);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{id}")
    @RequirePermission(Permissions.RULE_DELETE)
    public Response supprimer(@PathParam("id") Long id) {
        detectionEngine.supprimerRegle(id);
        return Response.noContent().build();
    }

    private Long obtenirUtilisateurIdCourant() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return principal.getUtilisateurId();
        }
        throw new NonAuthentifieException("Authentification requise.");
    }
}
