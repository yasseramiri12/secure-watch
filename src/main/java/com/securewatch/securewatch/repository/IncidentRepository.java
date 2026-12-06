package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.Commentaire;
import com.securewatch.securewatch.entity.HistoriqueIncident;
import com.securewatch.securewatch.entity.Incident;
import com.securewatch.securewatch.enumeration.StatutIncident;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

// Gère la persistance, la recherche et le suivi des incidents.
@ApplicationScoped
public class IncidentRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Incident> trouverParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Incident.class, id));
    }

    public Optional<Incident> trouverParReference(String reference) {
        Objects.requireNonNull(reference, "La référence est obligatoire.");
        return entityManager.createQuery(
                        "SELECT i FROM Incident i WHERE i.reference = :reference",
                        Incident.class)
                .setParameter("reference", reference)
                .getResultList()
                .stream()
                .findFirst();
    }

    public boolean existeParReference(String reference) {
        Objects.requireNonNull(reference, "La référence est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(i) FROM Incident i WHERE i.reference = :reference",
                        Long.class)
                .setParameter("reference", reference)
                .getSingleResult() > 0;
    }

    public boolean existeParAlerte(Long alerteId) {
        Objects.requireNonNull(alerteId, "L'identifiant de l'alerte est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(i) FROM Incident i WHERE i.alerte.id = :alerteId",
                        Long.class)
                .setParameter("alerteId", alerteId)
                .getSingleResult() > 0;
    }

    public List<Incident> trouverRecents(StatutIncident statut, int debut, int taille) {
        if (debut < 0 || taille < 1 || taille > 100) {
            throw new IllegalArgumentException("Pagination invalide.");
        }
        StringBuilder jpql = new StringBuilder(
                "SELECT i FROM Incident i LEFT JOIN FETCH i.assigneA");
        if (statut != null) {
            jpql.append(" WHERE i.statut = :statut");
        }
        jpql.append(" ORDER BY i.dateCreation DESC, i.id DESC");

        TypedQuery<Incident> requete = entityManager.createQuery(jpql.toString(), Incident.class);
        if (statut != null) {
            requete.setParameter("statut", statut);
        }
        return requete.setFirstResult(debut)
                .setMaxResults(taille)
                .getResultList();
    }

    public long compter(StatutIncident statut) {
        StringBuilder jpql = new StringBuilder("SELECT COUNT(i) FROM Incident i");
        if (statut != null) {
            jpql.append(" WHERE i.statut = :statut");
        }
        TypedQuery<Long> requete = entityManager.createQuery(jpql.toString(), Long.class);
        if (statut != null) {
            requete.setParameter("statut", statut);
        }
        return requete.getSingleResult();
    }

    public Map<StatutIncident, Long> compterParStatut() {
        List<Object[]> resultats = entityManager.createQuery(
                        "SELECT i.statut, COUNT(i) FROM Incident i GROUP BY i.statut",
                        Object[].class)
                .getResultList();
        Map<StatutIncident, Long> statistiques = new EnumMap<>(StatutIncident.class);
        for (Object[] ligne : resultats) {
            statistiques.put((StatutIncident) ligne[0], (Long) ligne[1]);
        }
        return statistiques;
    }

    public List<Commentaire> trouverCommentaires(Long incidentId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        return entityManager.createQuery(
                        "SELECT c FROM Commentaire c JOIN FETCH c.auteur "
                                + "WHERE c.incident.id = :incidentId ORDER BY c.dateCreation ASC",
                        Commentaire.class)
                .setParameter("incidentId", incidentId)
                .getResultList();
    }

    public List<HistoriqueIncident> trouverHistorique(Long incidentId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        return entityManager.createQuery(
                        "SELECT h FROM HistoriqueIncident h JOIN FETCH h.auteur "
                                + "WHERE h.incident.id = :incidentId ORDER BY h.dateAction ASC, h.id ASC",
                        HistoriqueIncident.class)
                .setParameter("incidentId", incidentId)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Incident enregistrer(Incident incident) {
        Objects.requireNonNull(incident, "L'incident est obligatoire.");
        entityManager.persist(incident);
        return incident;
    }
}
