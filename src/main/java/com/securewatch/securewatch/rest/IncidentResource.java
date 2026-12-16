package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.AjouterCommentaireRequest;
import com.securewatch.securewatch.dto.AssignerIncidentRequest;
import com.securewatch.securewatch.dto.ChangerStatutRequest;
import com.securewatch.securewatch.dto.CommentaireDto;
import com.securewatch.securewatch.dto.CreerIncidentRequest;
import com.securewatch.securewatch.dto.DefinirPrioriteRequest;
import com.securewatch.securewatch.dto.HistoriqueIncidentDto;
import com.securewatch.securewatch.dto.IncidentDto;
import com.securewatch.securewatch.enumeration.StatutIncident;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.security.SecureWatchPrincipal;
import com.securewatch.securewatch.service.IncidentService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.SecurityContext;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Path("/incidents")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class IncidentResource {

    @Inject
    private IncidentService incidentService;

    @Inject
    private SecurityContext securityContext;

    @GET
    @RequirePermission(Permissions.INCIDENT_READ)
    public List<IncidentDto> lister(
            @QueryParam("statut") StatutIncident statut,
            @QueryParam("debut") @DefaultValue("0") int debut,
            @QueryParam("taille") @DefaultValue("20") int taille) {
        return incidentService.consulterIncidents(statut, debut, taille);
    }

    @GET
    @Path("/{id}")
    @RequirePermission(Permissions.INCIDENT_READ)
    public IncidentDto consulter(@PathParam("id") Long id) {
        return incidentService.consulterIncident(id);
    }

    @POST
    @RequirePermission(Permissions.INCIDENT_CREATE)
    public Response creer(CreerIncidentRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        IncidentDto cree = incidentService.creerIncidentDepuisAlerte(
                requete.alerteId(),
                requete.priorite(),
                requete.assigneAId());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @PUT
    @Path("/{id}/assignation")
    @RequirePermission(Permissions.INCIDENT_ASSIGN)
    public Response assigner(@PathParam("id") Long id, AssignerIncidentRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        incidentService.attribuerIncident(id, requete.analysteId(), obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @PUT
    @Path("/{id}/statut")
    @RequirePermission(Permissions.INCIDENT_UPDATE)
    public Response changerStatut(@PathParam("id") Long id, ChangerStatutRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        incidentService.modifierStatutIncident(id, requete.statut(), obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @PUT
    @Path("/{id}/priorite")
    @RequirePermission(Permissions.INCIDENT_UPDATE)
    public Response definirPriorite(@PathParam("id") Long id, DefinirPrioriteRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        incidentService.definirPrioriteIncident(id, requete.priorite(), obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/cloturer")
    @RequirePermission(Permissions.INCIDENT_CLOSE)
    public Response cloturer(@PathParam("id") Long id) {
        incidentService.cloturerIncident(id, obtenirUtilisateurIdCourant());
        return Response.noContent().build();
    }

    @GET
    @Path("/{id}/commentaires")
    @RequirePermission(Permissions.INCIDENT_READ)
    public List<CommentaireDto> listerCommentaires(@PathParam("id") Long id) {
        return incidentService.consulterCommentaires(id);
    }

    @POST
    @Path("/{id}/commentaires")
    @RequirePermission(Permissions.INCIDENT_UPDATE)
    public Response ajouterCommentaire(@PathParam("id") Long id, AjouterCommentaireRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        CommentaireDto cree = incidentService.ajouterCommentaire(
                id, requete.contenu(), obtenirUtilisateurIdCourant());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @GET
    @Path("/{id}/historique")
    @RequirePermission(Permissions.INCIDENT_READ)
    public List<HistoriqueIncidentDto> consulterHistorique(@PathParam("id") Long id) {
        return incidentService.consulterHistoriqueIncident(id);
    }

    @GET
    @Path("/statistiques")
    @RequirePermission(Permissions.STATS_READ)
    public Map<StatutIncident, Long> statistiques() {
        return incidentService.obtenirStatistiquesIncidents();
    }

    private Long obtenirUtilisateurIdCourant() {
        if (securityContext.getCallerPrincipal() instanceof SecureWatchPrincipal principal) {
            return principal.getUtilisateurId();
        }
        throw new NonAuthentifieException("Authentification requise.");
    }
}
