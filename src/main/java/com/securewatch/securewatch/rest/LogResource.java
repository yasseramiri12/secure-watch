package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.integration.GraylogSearchPage;
import com.securewatch.securewatch.model.Log;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.service.LogIntegrationService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;

@Path("/logs")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class LogResource {

    private static final int FENETRE_PAR_DEFAUT_MINUTES = 15;
    static final int LIMITE_MAX = 500;

    @Inject
    private LogIntegrationService logIntegrationService;

    @GET
    @RequirePermission(Permissions.LOG_READ)
    public List<Log> rechercher(
            @QueryParam("requete") String requete,
            @QueryParam("debut") String debutParam,
            @QueryParam("fin") String finParam,
            @QueryParam("niveauMinimal") NiveauLog niveauMinimal) {

        LocalDateTime fin = parserDateOuDefaut(finParam, LocalDateTime.now(ZoneOffset.UTC));
        LocalDateTime debut = parserDateOuDefaut(debutParam, fin.minusMinutes(FENETRE_PAR_DEFAUT_MINUTES));
        return logIntegrationService.rechercherLogs(requete, debut, fin, niveauMinimal);
    }

    @GET
    @Path("/evenements")
    @RequirePermission(Permissions.LOG_READ)
    public GraylogSearchPage rechercherEvenementsSecurite(
            @QueryParam("requete") String requete,
            @QueryParam("debut") String debutParam,
            @QueryParam("fin") String finParam,
            @QueryParam("offset") @DefaultValue("0") int offset,
            @QueryParam("limit") @DefaultValue("50") int limit) {

        if (offset < 0) {
            throw new IllegalArgumentException("L'offset doit être supérieur ou égal à 0.");
        }
        if (limit < 1 || limit > LIMITE_MAX) {
            throw new IllegalArgumentException(
                    "La limite doit être comprise entre 1 et " + LIMITE_MAX + ".");
        }

        LocalDateTime fin = parserDateOuDefaut(finParam, LocalDateTime.now(ZoneOffset.UTC));
        LocalDateTime debut = parserDateOuDefaut(debutParam, fin.minusMinutes(FENETRE_PAR_DEFAUT_MINUTES));
        return logIntegrationService.rechercherPageEvenementsSecurite(requete, debut, fin, offset, limit);
    }

    @GET
    @Path("/{idMessage}")
    @RequirePermission(Permissions.LOG_READ)
    public Log consulterDetails(@PathParam("idMessage") String idMessage) {
        return logIntegrationService.consulterDetailsEvenement(idMessage)
                .orElseThrow(() -> new EntiteIntrouvableException("Événement Graylog introuvable."));
    }

    private static LocalDateTime parserDateOuDefaut(String valeur, LocalDateTime defaut) {
        if (valeur == null || valeur.isBlank()) {
            return defaut;
        }
        String texte = valeur.trim();
        try {
            return LocalDateTime.ofInstant(Instant.parse(texte), ZoneOffset.UTC);
        } catch (DateTimeParseException e1) {
            try {
                return OffsetDateTime.parse(texte).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
            } catch (DateTimeParseException e2) {
                try {
                    return LocalDateTime.parse(texte);
                } catch (DateTimeParseException e3) {
                    throw new IllegalArgumentException("Format de date invalide (ISO-8601 attendu).");
                }
            }
        }
    }
}
