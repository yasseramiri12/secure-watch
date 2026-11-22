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
@Table(name = "SW_COMMENTAIRES")
public class Commentaire {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "CONTENU", nullable = false, length = 2000)
    private String contenu;

    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "INCIDENT_ID", nullable = false)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "AUTEUR_ID", nullable = false)
    private Utilisateur auteur;

    protected Commentaire() {}

    public Commentaire(Incident incident, Utilisateur auteur, String contenu) {
        this.incident = Objects.requireNonNull(incident, "L'incident est obligatoire");
        this.auteur = Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        this.contenu = Objects.requireNonNull(contenu, "Le contenu est obligatoire");
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateCreation = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getContenu() {
        return contenu;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public Incident getIncident() {
        return incident;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }
}
