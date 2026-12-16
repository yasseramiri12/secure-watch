package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.AlerteDto;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.service.AlertService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;

@Path("/alertes")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class AlerteResource {

    @Inject
    private AlertService alertService;

    @GET
    @RequirePermission(Permissions.ALERT_READ)
    public List<AlerteDto> lister(
            @QueryParam("severite") SeveriteAlerte severite,
            @QueryParam("debut") @DefaultValue("0") int debut,
            @QueryParam("taille") @DefaultValue("20") int taille) {
        return alertService.consulterAlertes(severite, debut, taille);
    }

    @GET
    @Path("/{id}")
    @RequirePermission(Permissions.ALERT_READ)
    public AlerteDto consulter(@PathParam("id") Long id) {
        return alertService.consulterDetailsAlerte(id);
    }

    @GET
    @Path("/statistiques")
    @RequirePermission(Permissions.STATS_READ)
    public Map<SeveriteAlerte, Long> statistiques() {
        return alertService.obtenirStatistiquesAlertes();
    }
}
