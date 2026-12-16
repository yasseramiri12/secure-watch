package com.securewatch.securewatch.dto;

import java.util.List;

public record CreerUtilisateurRequest(
        String nomUtilisateur,
        String email,
        String nom,
        String prenom,
        String motDePasse,
        List<String> roles) {

    public CreerUtilisateurRequest {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }
}
