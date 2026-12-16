package com.securewatch.securewatch.security;

import jakarta.security.enterprise.CallerPrincipal;

import java.util.Objects;

public class SecureWatchPrincipal extends CallerPrincipal {

    private final Long utilisateurId;

    public SecureWatchPrincipal(Long utilisateurId, String nomUtilisateur) {
        super(Objects.requireNonNull(nomUtilisateur, "Le nom d'utilisateur est obligatoire."));
        this.utilisateurId = Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
    }

    public Long getUtilisateurId() {
        return utilisateurId;
    }
}
