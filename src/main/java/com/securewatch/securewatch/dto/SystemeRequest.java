package com.securewatch.securewatch.dto;

public record SystemeRequest(
        String nom,
        String nomHote,
        String adresseIP,
        String typeSysteme,
        String description) {
}
