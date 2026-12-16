package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;

import java.time.LocalDateTime;

public record RegleDetectionDto(
        Long id,
        String nom,
        String description,
        String critere,
        int seuil,
        int fenetreSecondes,
        NiveauLog niveauMinimal,
        SeveriteAlerte severiteAlerte,
        boolean active,
        LocalDateTime dateCreation,
        LocalDateTime dateModification,
        String creePar) {
}
