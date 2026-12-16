package com.securewatch.securewatch.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UtilisateurDto(
        Long id,
        String nomUtilisateur,
        String nom,
        String prenom,
        String email,
        boolean actif,
        LocalDateTime derniereConnexion,
        List<String> roles) {

    public UtilisateurDto {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }
}
