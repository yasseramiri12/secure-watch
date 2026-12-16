package com.securewatch.securewatch.dto;

public record SystemeDto(
        Long id,
        String nom,
        String nomHote,
        String adresseIP,
        String typeSysteme,
        String description) {
}
