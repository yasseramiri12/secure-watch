package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "SW_UTILISATEURS")
public class Utilisateur {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "NOM_UTILISATEUR", nullable = false, length = 60, unique = true)
    private String nomUtilisateur;
    @Column(name = "MOT_DE_PASSE_HACHE", nullable = false, length = 255)
    private String motDePasseHache;
    @Column(name = "NOM", nullable = false, length = 60)
    private String nom;
    @Column(name = "PRENOM", nullable = false, length = 60)
    private String prenom;
    @Column(name = "EMAIL", nullable = false, length = 100, unique = true)
    private String email;
    @Column(name = "ACTIF", nullable = false)
    private boolean actif;
    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;
    @Column(name = "DATE_MODIFICATION")
    private LocalDateTime dateModification;
    @Column(name = "DERNIERE_CONNEXION")
    private LocalDateTime derniereConnexion;
    @Column(name = "TENTATIVES_ECHEC", nullable = false)
    private int tentativesEchec;
    @Column(name = "VERROUILLE_JUSQUA")
    private LocalDateTime verrouilleJusqua;

    @Version
    private int version;

    public Utilisateur () {}

    public Utilisateur(String nomUtilisateur, String motDePasseHache, String nom, String prenom, String email, boolean actif) {
        this.nomUtilisateur = nomUtilisateur;
        this.motDePasseHache = motDePasseHache;
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.actif = actif;
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateCreation = LocalDateTime.now();
        this.tentativesEchec = 0;
    }

    @PreUpdate
    protected void avantModification() {
        dateModification = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getNomUtilisateur() { return nomUtilisateur; }
    public String getMotDePasseHache() { return motDePasseHache; }
    public String getNom() { return nom; }
    public String getPrenom() { return prenom; }
    public String getEmail() { return email; }
    public boolean isActif() { return actif; }
    public LocalDateTime getDateCreation() { return dateCreation; }
    public LocalDateTime getDerniereConnexion() { return derniereConnexion; }
    public int getTentativesEchec() { return tentativesEchec; }
    public LocalDateTime getVerrouilleJusqua() { return verrouilleJusqua; }

    public void setNom(String nom) { this.nom = nom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Utilisateur autre)) return false;
        return nomUtilisateur.equals(autre.getNomUtilisateur());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(nomUtilisateur);
    }
}
