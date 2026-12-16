package com.securewatch.securewatch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Entity
@Table(name = "SW_COLLECTE_CHECKPOINTS",
        uniqueConstraints = @UniqueConstraint(
                name = "UK_CHECKPOINT_CLE_FLUX",
                columnNames = {"CLE_FLUX"}))
public class CollecteCheckpoint {

    private static final int LONGUEUR_MAX_IDS_FENETRE = 1900;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "CLE_FLUX", nullable = false, updatable = false, length = 100)
    private String cleFlux;

    @Column(name = "DERNIER_HORODATAGE", nullable = false)
    private LocalDateTime dernierHorodatage;

    @Column(name = "DERNIER_ID_GRAYLOG", length = 100)
    private String dernierIdGraylog;

    @Column(name = "DERNIERS_IDS_FENETRE", length = 2000)
    private String derniersIdsFenetre;

    @Column(name = "DERNIERE_EXECUTION", nullable = false)
    private LocalDateTime derniereExecution;

    @Version
    @Column(name = "VERSION")
    private int version;

    protected CollecteCheckpoint() {
    }

    public CollecteCheckpoint(String cleFlux, LocalDateTime dernierHorodatage,
                              String dernierIdGraylog, Collection<String> idsFenetre,
                              LocalDateTime derniereExecution) {
        this.cleFlux = Objects.requireNonNull(cleFlux, "La clé du flux est obligatoire.");
        if (cleFlux.isBlank()) {
            throw new IllegalArgumentException("La clé du flux ne peut pas être vide.");
        }
        this.dernierHorodatage = Objects.requireNonNull(dernierHorodatage, "Le dernier horodatage est obligatoire.");
        this.derniereExecution = Objects.requireNonNull(derniereExecution, "La date d'exécution est obligatoire.");
        this.dernierIdGraylog = dernierIdGraylog;
        this.derniersIdsFenetre = encoderIdsFenetre(idsFenetre);
    }

    public Long getId() {
        return id;
    }

    public String getCleFlux() {
        return cleFlux;
    }

    public LocalDateTime getDernierHorodatage() {
        return dernierHorodatage;
    }

    public String getDernierIdGraylog() {
        return dernierIdGraylog;
    }

    public String getDerniersIdsFenetre() {
        return derniersIdsFenetre;
    }

    public LocalDateTime getDerniereExecution() {
        return derniereExecution;
    }

    public int getVersion() {
        return version;
    }

    public Set<String> extraireIdsFenetre() {
        if (derniersIdsFenetre == null || derniersIdsFenetre.isBlank()) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (String partie : derniersIdsFenetre.split(",")) {
            String nettoye = partie.trim();
            if (!nettoye.isEmpty()) {
                ids.add(nettoye);
            }
        }
        return Set.copyOf(ids);
    }

    public void avancer(LocalDateTime nouveauDernierHorodatage,
                        String nouveauDernierIdGraylog,
                        Collection<String> idsFenetreRecents,
                        LocalDateTime dateExecution) {
        Objects.requireNonNull(nouveauDernierHorodatage, "Le nouvel horodatage est obligatoire.");
        Objects.requireNonNull(dateExecution, "La date d'exécution est obligatoire.");
        String idsEncodes = encoderIdsFenetre(idsFenetreRecents);
        this.dernierHorodatage = nouveauDernierHorodatage;
        this.dernierIdGraylog = nouveauDernierIdGraylog;
        this.derniersIdsFenetre = idsEncodes;
        this.derniereExecution = dateExecution;
    }

    public void marquerExecutionSansNouveauMessage(LocalDateTime dateExecution) {
        this.derniereExecution = Objects.requireNonNull(dateExecution, "La date d'exécution est obligatoire.");
    }

    private static String encoderIdsFenetre(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        List<String> liste = new ArrayList<>();
        for (String id : ids) {
            if (id != null && !id.isBlank()) {
                liste.add(id.trim());
            }
        }
        if (liste.isEmpty()) {
            return null;
        }
        // Conserver en priorité les identifiants les plus récents en fin de collection
        StringBuilder sb = new StringBuilder();
        for (int i = liste.size() - 1; i >= 0; i--) {
            String candidat = liste.get(i);
            int ajout = (sb.isEmpty() ? 0 : 1) + candidat.length();
            if (sb.length() + ajout > LONGUEUR_MAX_IDS_FENETRE) {
                break;
            }
            if (!sb.isEmpty()) {
                sb.insert(0, ',');
            }
            sb.insert(0, candidat);
        }
        return sb.isEmpty() ? null : sb.toString();
    }
}
