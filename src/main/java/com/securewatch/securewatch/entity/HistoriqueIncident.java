package com.securewatch.securewatch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "SW_HISTORIQUES_INCIDENTS")
public class HistoriqueIncident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "ACTION", nullable = false, length = 50)
    private String action;

    @Column(name = "ANCIENNE_VALEUR", length = 255)
    private String ancienneValeur;

    @Column(name = "NOUVELLE_VALEUR", length = 255)
    private String nouvelleValeur;

    @Column(name = "DATE_ACTION", nullable = false, updatable = false)
    private LocalDateTime dateAction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "INCIDENT_ID", nullable = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "AUTEUR_ID", nullable = false)
    private Utilisateur auteur;

    protected HistoriqueIncident() {}

    public HistoriqueIncident(Incident incident, Utilisateur auteur, String action,
                              String ancienneValeur, String nouvelleValeur) {
        this.incident = Objects.requireNonNull(incident, "L'incident est obligatoire");
        this.auteur = Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        this.action = Objects.requireNonNull(action, "L'action est obligatoire");
        this.ancienneValeur = ancienneValeur;
        this.nouvelleValeur = nouvelleValeur;
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateAction = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getAction() {
        return action;
    }

    public String getAncienneValeur() {
        return ancienneValeur;
    }

    public String getNouvelleValeur() {
        return nouvelleValeur;
    }

    public LocalDateTime getDateAction() {
        return dateAction;
    }

    public Incident getIncident() {
        return incident;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }
}
