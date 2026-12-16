package com.securewatch.securewatch.dto;

import java.time.LocalDateTime;

public record HistoriqueIncidentDto(
        Long id,
        String action,
        String ancienneValeur,
        String nouvelleValeur,
        LocalDateTime dateAction,
        Long auteurId,
        String auteurNomUtilisateur) {
}
