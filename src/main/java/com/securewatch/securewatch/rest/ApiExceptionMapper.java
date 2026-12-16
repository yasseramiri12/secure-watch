package com.securewatch.securewatch.rest;

import com.securewatch.securewatch.dto.ErreurDto;
import com.securewatch.securewatch.exception.AccesRefuseException;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.exception.GraylogException;
import com.securewatch.securewatch.exception.NonAuthentifieException;
import com.securewatch.securewatch.exception.RegleMetierException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.LocalDateTime;

@Provider
public class ApiExceptionMapper implements ExceptionMapper<RuntimeException> {

    @Override
    public Response toResponse(RuntimeException exception) {
        if (exception instanceof WebApplicationException webEx) {
            return webEx.getResponse();
        }

        Response.Status statut;
        if (exception instanceof NonAuthentifieException) {
            statut = Response.Status.UNAUTHORIZED;
        } else if (exception instanceof AccesRefuseException) {
            statut = Response.Status.FORBIDDEN;
        } else if (exception instanceof EntiteIntrouvableException) {
            statut = Response.Status.NOT_FOUND;
        } else if (exception instanceof ConflitException || exception instanceof IllegalStateException) {
            statut = Response.Status.CONFLICT;
        } else if (exception instanceof RegleMetierException) {
            statut = Response.Status.BAD_REQUEST;
        } else if (exception instanceof IllegalArgumentException || exception instanceof NullPointerException) {
            statut = Response.Status.BAD_REQUEST;
        } else if (exception instanceof GraylogException) {
            statut = Response.Status.BAD_GATEWAY;
        } else {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(new ErreurDto(500, "Erreur interne du serveur.", LocalDateTime.now()))
                    .build();
        }

        ErreurDto erreur = new ErreurDto(
                statut.getStatusCode(),
                exception.getMessage(),
                LocalDateTime.now());

        return Response.status(statut)
                .type(MediaType.APPLICATION_JSON)
                .entity(erreur)
                .build();
    }
}
