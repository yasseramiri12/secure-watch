package com.securewatch.securewatch.entity;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "SW_REGLES_DETECTION")
public class RegleDetection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOM", nullable = false, length = 100)
    private String nom;

    @Column(name = "DESCRIPTION", length = 255)
    private String description;

    @Column(name = "CRITERE", nullable = false, length = 1000)
    private String critere;

    @Column(name = "SEUIL", nullable = false)
    private int seuil;

    @Column(name = "FENETRE_SECONDES", nullable = false)
    private int fenetreSecondes;

    @Enumerated(EnumType.STRING)
    @Column(name = "NIVEAU_MINIMAL", nullable = false, length = 20)
    private NiveauLog niveauMinimal;

    @Enumerated(EnumType.STRING)
    @Column(name = "SEVERITE_ALERTE", nullable = false, length = 20)
    private SeveriteAlerte severiteAlerte;

    @Column(name = "ACTIVE", nullable = false)
    private boolean active;

    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "DATE_MODIFICATION")
    private LocalDateTime dateModification;

    @Version
    @Column(name = "VERSION")
    private int version;

    protected RegleDetection() {}

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getDescription() {
        return description;
    }

    public String getCritere() {
        return critere;
    }

    public int getSeuil() {
        return seuil;
    }

    public int getFenetreSecondes() {
        return fenetreSecondes;
    }

    public NiveauLog getNiveauMinimal() {
        return niveauMinimal;
    }

    public SeveriteAlerte getSeveriteAlerte() {
        return severiteAlerte;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public LocalDateTime getDateModification() {
        return dateModification;
    }

    public int getVersion() {
        return version;
    }
}

