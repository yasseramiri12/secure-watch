package com.securewatch.securewatch.entity;

import com.securewatch.securewatch.enumeration.PrioriteIncident;
import com.securewatch.securewatch.enumeration.StatutIncident;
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
@Table(name = "SW_INCIDENTS")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "REFERENCE", nullable = false, unique = true, updatable = false, length = 30)
    private String reference;

    @Column(name = "TITRE", nullable = false, length = 150)
    private String titre;

    @Column(name = "DESCRIPTION", length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUT", nullable = false, length = 20)
    private StatutIncident statut;

    @Enumerated(EnumType.STRING)
    @Column(name = "PRIORITE", nullable = false, length = 20)
    private PrioriteIncident priorite;

    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "DATE_MISE_A_JOUR")
    private LocalDateTime dateMiseAJour;

    @Column(name = "DATE_CLOTURE")
    private LocalDateTime dateCloture;

    @Version
    @Column(name = "VERSION")
    private int version;

    protected Incident() {}

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public String getTitre() {
        return titre;
    }

    public String getDescription() {
        return description;
    }

    public StatutIncident getStatut() {
        return statut;
    }

    public PrioriteIncident getPriorite() {
        return priorite;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public LocalDateTime getDateMiseAJour() {
        return dateMiseAJour;
    }

    public LocalDateTime getDateCloture() {
        return dateCloture;
    }

    public int getVersion() {
        return version;
    }
}

