package com.securewatch.securewatch.dto;

import java.time.LocalDateTime;

public record CommentaireDto(
        Long id,
        String contenu,
        LocalDateTime dateCreation,
        Long auteurId,
        String auteurNomUtilisateur) {
}
