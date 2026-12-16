package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.SystemeDto;
import com.securewatch.securewatch.dto.SystemeRequest;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.service.SystemeService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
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

@Path("/systemes")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class SystemeResource {

    @Inject
    private SystemeService systemeService;

    @GET
    @RequirePermission(Permissions.SYSTEM_READ)
    public List<SystemeDto> lister() {
        return systemeService.consulterTous();
    }

    @GET
    @Path("/{id}")
    @RequirePermission(Permissions.SYSTEM_READ)
    public SystemeDto consulter(@PathParam("id") Long id) {
        return systemeService.consulterParId(id);
    }

    @POST
    @RequirePermission(Permissions.SYSTEM_MANAGE)
    public Response creer(SystemeRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        SystemeDto cree = systemeService.creer(
                requete.nom(),
                requete.nomHote(),
                requete.adresseIP(),
                requete.typeSysteme(),
                requete.description());
        return Response.status(Response.Status.CREATED).entity(cree).build();
    }

    @PUT
    @Path("/{id}")
    @RequirePermission(Permissions.SYSTEM_MANAGE)
    public SystemeDto modifier(@PathParam("id") Long id, SystemeRequest requete) {
        Objects.requireNonNull(requete, "Le corps de la requête est obligatoire.");
        return systemeService.modifier(
                id,
                requete.nom(),
                requete.nomHote(),
                requete.adresseIP(),
                requete.typeSysteme(),
                requete.description());
    }
}
