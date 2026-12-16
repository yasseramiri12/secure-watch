package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.ResultatAnalyseDto;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.RequirePermission;
import com.securewatch.securewatch.service.LogAnalysisService;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/analyses")
@RequestScoped
@Produces(MediaType.APPLICATION_JSON)
public class AnalyseResource {

    @Inject
    private LogAnalysisService logAnalysisService;

    @POST
    @Path("/lancer")
    @RequirePermission(Permissions.LOG_READ)
    public ResultatAnalyseDto lancer() {
        return logAnalysisService.lancerAnalyse();
    }
}
