package com.securewatch.securewatch.security;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.Pbkdf2PasswordHash;

import java.util.Map;
import java.util.Objects;

@ApplicationScoped
public class HachageMotDePasse {

    private static final String ALGORITHME = "PBKDF2WithHmacSHA256";
    private static final String ITERATIONS = "600000";
    private static final String TAILLE_SEL_OCTETS = "32";
    private static final String TAILLE_CLE_OCTETS = "32";

    @Inject
    private Pbkdf2PasswordHash pbkdf2PasswordHash;

    @PostConstruct
    public void initialiser() {
        pbkdf2PasswordHash.initialize(Map.of(
                "Pbkdf2PasswordHash.Algorithm", ALGORITHME,
                "Pbkdf2PasswordHash.Iterations", ITERATIONS,
                "Pbkdf2PasswordHash.SaltSizeBytes", TAILLE_SEL_OCTETS,
                "Pbkdf2PasswordHash.KeySizeBytes", TAILLE_CLE_OCTETS
        ));
    }

    public String hacher(char[] motDePasse) {
        Objects.requireNonNull(motDePasse, "Le mot de passe est obligatoire.");
        return pbkdf2PasswordHash.generate(motDePasse);
    }

    public boolean verifier(char[] motDePasse, String hachage) {
        Objects.requireNonNull(motDePasse, "Le mot de passe est obligatoire.");
        Objects.requireNonNull(hachage, "Le hachage est obligatoire.");
        return pbkdf2PasswordHash.verify(motDePasse, hachage);
    }
}
