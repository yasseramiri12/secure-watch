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
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.CascadeType;
import jakarta.persistence.FetchType;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Entity
@Table(name = "SW_INCIDENTS")
public class Incident {

    private static final String ACTION_ASSIGNATION = "ASSIGNATION";
    private static final String ACTION_STATUT = "CHANGEMENT_STATUT";
    private static final String ACTION_PRIORITE = "CHANGEMENT_PRIORITE";
    private static final String ACTION_CLOTURE = "CLOTURE";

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

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ALERTE_ID", nullable = false, unique = true)
    private Alerte alerte;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ASSIGNE_A_ID")
    private Utilisateur assigneA;

    @OneToMany(mappedBy = "incident", cascade = CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("dateCreation ASC")
    private Set<Commentaire> commentaires = new HashSet<>();

    @OneToMany(mappedBy = "incident", cascade = CascadeType.PERSIST,
            fetch = FetchType.LAZY)
    @OrderBy("dateAction ASC")
    private Set<HistoriqueIncident> historique = new HashSet<>();

    protected Incident() {}

    public Incident(String reference, String titre, String description, StatutIncident statut,
                    PrioriteIncident priorite, Alerte alerte, Utilisateur assigneA) {
        this.reference = Objects.requireNonNull(reference, "La référence est obligatoire");
        this.titre = Objects.requireNonNull(titre, "Le titre est obligatoire");
        this.description = description;
        this.statut = Objects.requireNonNull(statut, "Le statut est obligatoire");
        this.priorite = Objects.requireNonNull(priorite, "La priorité est obligatoire");
        this.alerte = Objects.requireNonNull(alerte, "L'alerte est obligatoire");
        this.assigneA = assigneA;
    }

    @PrePersist
    protected void avantInsertion() {
        this.dateCreation = LocalDateTime.now();
    }

    @PreUpdate
    protected void avantModification() {
        this.dateMiseAJour = LocalDateTime.now();
    }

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
    public Alerte getAlerte() {
        return alerte;
    }
    public Utilisateur getAssigneA() {
        return assigneA;
    }
    public Set<Commentaire> getCommentaires() {
        return Collections.unmodifiableSet(commentaires);
    }
    public Set<HistoriqueIncident> getHistorique() {
        return Collections.unmodifiableSet(historique);
    }

    private void tracer(String action, String ancienneValeur, String nouvelleValeur, Utilisateur auteur) {
        this.historique.add(new HistoriqueIncident(this, auteur, action, ancienneValeur, nouvelleValeur));
    }

    private void verifierNonCloture() {
        if (estCloture()) {
            throw new IllegalStateException("L'incident est clôturé");
        }
    }

    public boolean estCloture() {
        return statut == StatutIncident.CLOTURE;
    }

    public void assigner(Utilisateur analyste, Utilisateur auteur) {
        Objects.requireNonNull(analyste, "L'analyste est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        verifierNonCloture();
        if (analyste.equals(this.assigneA)) {
            return;
        }
        String ancienneValeur = this.assigneA == null ? null : this.assigneA.getNomUtilisateur();
        this.assigneA = analyste;
        tracer(ACTION_ASSIGNATION, ancienneValeur, analyste.getNomUtilisateur(), auteur);
    }

    public void changerStatut(StatutIncident nouveauStatut, Utilisateur auteur) {
        Objects.requireNonNull(nouveauStatut, "Le nouveau statut est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        verifierNonCloture();
        if (nouveauStatut == StatutIncident.CLOTURE) {
            throw new IllegalArgumentException("Utiliser cloturer() pour clôturer un incident");
        }
        if (nouveauStatut == this.statut) {
            return;
        }
        tracer(ACTION_STATUT, this.statut.name(), nouveauStatut.name(), auteur);
        this.statut = nouveauStatut;
    }

    public void definirPriorite(PrioriteIncident nouvellePriorite, Utilisateur auteur) {
        Objects.requireNonNull(nouvellePriorite, "La nouvelle priorité est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        verifierNonCloture();
        if (nouvellePriorite == this.priorite) {
            return;
        }
        tracer(ACTION_PRIORITE, this.priorite.name(), nouvellePriorite.name(), auteur);
        this.priorite = nouvellePriorite;
    }

    public Commentaire ajouterCommentaire(Utilisateur auteur, String contenu) {
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        Objects.requireNonNull(contenu, "Le contenu est obligatoire");
        verifierNonCloture();
        if (contenu.isBlank()) {
            throw new IllegalArgumentException("Le contenu ne peut pas être vide");
        }
        Commentaire commentaire = new Commentaire(this, auteur, contenu.trim());
        this.commentaires.add(commentaire);
        return commentaire;
    }

    public void cloturer(Utilisateur auteur) {
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        verifierNonCloture();
        tracer(ACTION_CLOTURE, this.statut.name(), StatutIncident.CLOTURE.name(), auteur);
        this.statut = StatutIncident.CLOTURE;
        this.dateCloture = LocalDateTime.now();
    }
}
