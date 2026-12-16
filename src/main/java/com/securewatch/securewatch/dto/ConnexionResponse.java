package com.securewatch.securewatch.dto;

public record ConnexionResponse(
        String token,
        String type,
        long expireDansSecondes,
        UtilisateurDto utilisateur) {
}
