package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;

public record RegleDetectionRequest(
        String nom,
        String description,
        String critere,
        int seuil,
        int fenetreSecondes,
        NiveauLog niveauMinimal,
        SeveriteAlerte severiteAlerte,
        boolean active) {
}
