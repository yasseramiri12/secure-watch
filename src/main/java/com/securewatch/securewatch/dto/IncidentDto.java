package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.PrioriteIncident;
import com.securewatch.securewatch.enumeration.StatutIncident;

import java.time.LocalDateTime;

public record IncidentDto(
        Long id,
        String reference,
        String titre,
        String description,
        StatutIncident statut,
        PrioriteIncident priorite,
        LocalDateTime dateCreation,
        LocalDateTime dateMiseAJour,
        LocalDateTime dateCloture,
        Long alerteId,
        Long assigneAId,
        String assigneANomUtilisateur) {
}
