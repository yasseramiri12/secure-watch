package com.securewatch.securewatch.entity;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.model.Log;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CREE_PAR_ID", nullable = false)
    private Utilisateur creePar;

    protected RegleDetection() {}

    public RegleDetection(String nom, String description, String critere, int seuil,
                           int fenetreSecondes, NiveauLog niveauMinimal,
                           SeveriteAlerte severiteAlerte, boolean active,
                           Utilisateur creePar) {
        validerSeuils(seuil, fenetreSecondes);
        this.nom = Objects.requireNonNull(nom, "Le nom est obligatoire");
        this.description = description;
        this.critere = Objects.requireNonNull(critere, "Le critère est obligatoire");
        this.seuil = seuil;
        this.fenetreSecondes = fenetreSecondes;
        this.niveauMinimal = Objects.requireNonNull(niveauMinimal, "Le niveau minimal est obligatoire");
        this.severiteAlerte = Objects.requireNonNull(severiteAlerte, "La sévérité est obligatoire");
        this.active = active;
        this.creePar = Objects.requireNonNull(creePar, "Le créateur est obligatoire");
    }

    private static void validerSeuils(int seuil, int fenetreSecondes) {
        if (seuil < 1) {
            throw new IllegalArgumentException("Le seuil doit être supérieur ou égal à 1");
        }
        if (fenetreSecondes < 1) {
            throw new IllegalArgumentException("La fenêtre doit être supérieure ou égale à 1 seconde");
        }
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateCreation = LocalDateTime.now();
    }

    @PreUpdate
    protected void avantModification() {
        this.dateModification = LocalDateTime.now();
    }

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
    public Utilisateur getCreePar() {
        return creePar;
    }

    public void activer() {
        this.active = true;
    }
    public void desactiver() {
        this.active = false;
    }

    public void modifier(String nom, String description, String critere, int seuil,
                         int fenetreSecondes, NiveauLog niveauMinimal, SeveriteAlerte severiteAlerte) {
        Objects.requireNonNull(nom, "Le nom est obligatoire");
        Objects.requireNonNull(critere, "Le critère est obligatoire");
        Objects.requireNonNull(niveauMinimal, "Le niveau minimal est obligatoire");
        Objects.requireNonNull(severiteAlerte, "La sévérité est obligatoire");
        validerSeuils(seuil, fenetreSecondes);
        this.nom = nom;
        this.description = description;
        this.critere = critere;
        this.seuil = seuil;
        this.fenetreSecondes = fenetreSecondes;
        this.niveauMinimal = niveauMinimal;
        this.severiteAlerte = severiteAlerte;
    }

    public List<Log> evaluer(List<Log> logs) {
        if (!active || logs == null || logs.isEmpty()) {
            return List.of();
        }

        // 1. Garder les logs assez graves qui contiennent le critère (sans modifier la liste reçue)
        List<Log> correspondants = new ArrayList<>();
        for (Log log : logs) {
            if (log != null && log.atteintNiveau(niveauMinimal) && log.contient(critere)) {
                correspondants.add(log);
            }
        }
        if (correspondants.size() < seuil) {
            return List.of();
        }

        // 2. Trier par date croissante
        correspondants.sort(Comparator.comparing(Log::getHorodatage));

        // 3. Fenêtre glissante : debut avance quand l'écart dépasse la fenêtre
        Duration fenetre = Duration.ofSeconds(fenetreSecondes);
        int debut = 0;
        for (int fin = 0; fin < correspondants.size(); fin++) {
            while (!dansLaFenetre(correspondants.get(debut), correspondants.get(fin), fenetre)) {
                debut++;
            }
            if (fin - debut + 1 >= seuil) {
                // Seuil atteint : on garde aussi les logs suivants encore dans la fenêtre
                int dernier = fin;
                while (dernier + 1 < correspondants.size()
                        && dansLaFenetre(correspondants.get(debut), correspondants.get(dernier + 1), fenetre)) {
                    dernier++;
                }
                return List.copyOf(correspondants.subList(debut, dernier + 1));
            }
        }
        return List.of();
    }   //COMPRENDRE CETTE METHODE (et encore pour une deuxieme fois)

    // Fenêtre inclusive : un écart exactement égal à la fenêtre est accepté
    private static boolean dansLaFenetre(Log premier, Log dernier, Duration fenetre) {
        return Duration.between(premier.getHorodatage(), dernier.getHorodatage())
                .compareTo(fenetre) <= 0;
    }
}
