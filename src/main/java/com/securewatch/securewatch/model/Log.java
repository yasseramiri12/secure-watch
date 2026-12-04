package com.securewatch.securewatch.model;

import com.securewatch.securewatch.enumeration.NiveauLog;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class Log {
    private final String idGraylog;
    private final LocalDateTime horodatage;
    private final String source;
    private final String message;
    private final NiveauLog niveau;
    private final Map<String, String> champsSupplementaires;

    public Log(String idGraylog, LocalDateTime horodatage, String source, String message, NiveauLog niveau, Map<String, String> champsSupplementaires) {
        if (idGraylog == null || idGraylog.isBlank()) {
            throw new IllegalArgumentException("L'identifiant Graylog ne peut pas être nul ou vide.");
        }
        if (horodatage == null) {
            throw new IllegalArgumentException("L'horodatage ne peut pas être nul.");
        }
        this.idGraylog = idGraylog;
        this.horodatage = horodatage;
        this.source = source;
        this.message = message;
        this.niveau = niveau;
        this.champsSupplementaires = champsSupplementaires == null
                ? Map.of()
                : Collections.unmodifiableMap(new HashMap<>(champsSupplementaires));    }

    public String getIdGraylog() { return idGraylog;}
    public LocalDateTime getHorodatage() { return horodatage; }
    public String getSource() { return source; }
    public String getMessage() { return message; }
    public NiveauLog getNiveau() { return niveau; }
    public Map<String, String> getChampsSupplementaires() { return champsSupplementaires;}

    public boolean contient(String motCle) {
        if (motCle == null || motCle.isEmpty()) {
            return false;
        }

        String motCleLower = motCle.toLowerCase(Locale.ROOT);

        if ((message != null && message.toLowerCase(Locale.ROOT).contains(motCleLower)) ||
            (source != null && source.toLowerCase(Locale.ROOT).contains(motCleLower))) {
            return true;
        }

        if (champsSupplementaires != null) {
            for (Map.Entry<String, String> entry : champsSupplementaires.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if ((key != null && key.toLowerCase(Locale.ROOT).contains(motCleLower)) ||
                    (value != null && value.toLowerCase(Locale.ROOT).contains(motCleLower))) {
                    return true;
                }
            }
        }

        return false;
    }

    // Relies on the declaration order of NiveauLog: least severe to most severe.
    // If the enum order changes, this method becomes wrong.
    public boolean atteintNiveau(NiveauLog niveauRecherche) {
        if (niveau == null || niveauRecherche == null) {
            return false;
        }
        return niveau.ordinal() >= niveauRecherche.ordinal();
    }

    private static boolean contientIgnorantCasse(String texte, String rechercheMinuscule) {
        return texte != null && texte.toLowerCase(Locale.ROOT).contains(rechercheMinuscule);
    }

}
