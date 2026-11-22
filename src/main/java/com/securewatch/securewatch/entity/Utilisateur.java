package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "SW_UTILISATEURS")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOM_UTILISATEUR", nullable = false, length = 60, unique = true, updatable = false)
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
    private int tentativesEchec = 0;

    @Column(name = "VERROUILLE_JUSQUA")
    private LocalDateTime verrouilleJusqua;

    @Version
    @Column(name = "VERSION")
    private int version;

    protected Utilisateur() {}

    public Utilisateur(String nomUtilisateur, String motDePasseHache, String nom,
                       String prenom, String email, boolean actif) {
        this.nomUtilisateur = normaliser(nomUtilisateur);
        this.motDePasseHache = Objects.requireNonNull(motDePasseHache, "Le hachage est obligatoire");
        this.nom = Objects.requireNonNull(nom, "Le nom est obligatoire");
        this.prenom = Objects.requireNonNull(prenom, "Le prénom est obligatoire");
        this.email = normaliser(email);
        this.actif = actif;
    }

    // Oracle compare le texte avec la casse : on stocke en minuscules
    private static String normaliser(String valeur) {
        return Objects.requireNonNull(valeur, "Valeur obligatoire")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateCreation = LocalDateTime.now();
    }

    @PreUpdate
    protected void avantModification() {
        this.dateModification = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getNomUtilisateur() { return nomUtilisateur; }
    public String getMotDePasseHache() { return motDePasseHache; }
    public String getNom() { return nom; }
    public String getPrenom() { return prenom; }
    public String getEmail() { return email; }
    public boolean isActif() { return actif; }
    public LocalDateTime getDateCreation() { return dateCreation; }
    public LocalDateTime getDateModification() { return dateModification; }
    public LocalDateTime getDerniereConnexion() { return derniereConnexion; }
    public int getTentativesEchec() { return tentativesEchec; }
    public LocalDateTime getVerrouilleJusqua() { return verrouilleJusqua; }

    public void setNom(String nom) { this.nom = nom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }

    public void modifierEmail(String email) {
        this.email = normaliser(email);
    }

    public void changerMotDePasseHache(String nouveauHachage) {
        this.motDePasseHache = Objects.requireNonNull(nouveauHachage, "Le hachage est obligatoire");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Utilisateur autre)) return false;
        return Objects.equals(nomUtilisateur, autre.getNomUtilisateur());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(nomUtilisateur);
    }
}