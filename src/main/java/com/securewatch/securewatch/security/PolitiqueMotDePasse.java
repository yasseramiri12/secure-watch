package com.securewatch.securewatch.security;

public final class PolitiqueMotDePasse {

    private static final int LONGUEUR_MIN = 12;
    private static final int LONGUEUR_MAX = 128;

    private PolitiqueMotDePasse() {}

    public static void valider(char[] motDePasse) {
        if (motDePasse == null || motDePasse.length < LONGUEUR_MIN || motDePasse.length > LONGUEUR_MAX) {
            throw new IllegalArgumentException("Le mot de passe doit contenir entre 12 et 128 caractères.");
        }
        boolean uniquementEspaces = true;
        for (char c : motDePasse) {
            if (!Character.isWhitespace(c)) {
                uniquementEspaces = false;
                break;
            }
        }
        if (uniquementEspaces) {
            throw new IllegalArgumentException("Le mot de passe ne peut pas être composé uniquement d'espaces.");
        }
    }
}
