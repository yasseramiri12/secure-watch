package com.securewatch.securewatch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "SW_SYSTEMES")
public class Systeme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOM", nullable = false, length = 100)
    private String nom;

    @Column(name = "NOM_HOTE", nullable = false, unique = true, length = 255)
    private String nomHote;

    @Column(name = "ADRESSE_IP", length = 45)
    private String adresseIP;

    @Column(name = "TYPE_SYSTEME", nullable = false, length = 50)
    private String typeSysteme;

    @Column(name = "DESCRIPTION", length = 255)
    private String description;

    protected Systeme() {}

    public Systeme(String nom, String nomHote, String adresseIP, String typeSysteme, String description) {
        this.nom = Objects.requireNonNull(nom, "Le nom est obligatoire");
        this.nomHote = normaliserHote(nomHote);
        this.adresseIP = adresseIP;
        this.typeSysteme = Objects.requireNonNull(typeSysteme, "Le type de système est obligatoire");
        this.description = description;
    }

    private static String normaliserHote(String valeur) {
        return Objects.requireNonNull(valeur, "Le nom d'hôte est obligatoire")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getNomHote() {
        return nomHote;
    }

    public String getAdresseIP() {
        return adresseIP;
    }

    public String getTypeSysteme() {
        return typeSysteme;
    }

    public String getDescription() {
        return description;
    }

    public void modifier(String nom, String nomHote, String adresseIP, String typeSysteme, String description) {
        Objects.requireNonNull(nom, "Le nom est obligatoire");
        Objects.requireNonNull(typeSysteme, "Le type de système est obligatoire");
        String hoteNormalise = normaliserHote(nomHote);
        this.nom = nom;
        this.nomHote = hoteNormalise;
        this.adresseIP = adresseIP;
        this.typeSysteme = typeSysteme;
        this.description = description;
    }

    public boolean correspondA(String sourceLog) {
        if (sourceLog == null) {
            return false;
        }
        String sourceNettoyee = sourceLog.trim();
        return sourceNettoyee.equalsIgnoreCase(this.nomHote)
                || (this.adresseIP != null && sourceNettoyee.equalsIgnoreCase(this.adresseIP));
    }
}
