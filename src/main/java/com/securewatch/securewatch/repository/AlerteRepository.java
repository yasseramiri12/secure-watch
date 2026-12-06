package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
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

// Gère la persistance, la recherche paginée et les statistiques des alertes.
@ApplicationScoped
public class AlerteRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Alerte> trouverParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Alerte.class, id));
    }

    public Optional<Alerte> trouverAvecDetailsParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return entityManager.createQuery(
                        "SELECT DISTINCT a FROM Alerte a "
                                + "JOIN FETCH a.systeme "
                                + "JOIN FETCH a.regle "
                                + "LEFT JOIN FETCH a.identifiantsLogsGraylog "
                                + "LEFT JOIN FETCH a.incident "
                                + "WHERE a.id = :id",
                        Alerte.class)
                .setParameter("id", id)
                .getResultList()
                .stream()
                .findFirst();
    }

    public List<Alerte> trouverRecentes(SeveriteAlerte severite, int debut, int taille) {
        if (debut < 0 || taille < 1 || taille > 100) {
            throw new IllegalArgumentException("Pagination invalide.");
        }
        StringBuilder jpql = new StringBuilder(
                "SELECT a FROM Alerte a JOIN FETCH a.systeme JOIN FETCH a.regle");
        if (severite != null) {
            jpql.append(" WHERE a.severite = :severite");
        }
        jpql.append(" ORDER BY a.dateGeneration DESC, a.id DESC");

        TypedQuery<Alerte> requete = entityManager.createQuery(jpql.toString(), Alerte.class);
        if (severite != null) {
            requete.setParameter("severite", severite);
        }
        return requete.setFirstResult(debut)
                .setMaxResults(taille)
                .getResultList();
    }

    public long compter(SeveriteAlerte severite) {
        StringBuilder jpql = new StringBuilder("SELECT COUNT(a) FROM Alerte a");
        if (severite != null) {
            jpql.append(" WHERE a.severite = :severite");
        }
        TypedQuery<Long> requete = entityManager.createQuery(jpql.toString(), Long.class);
        if (severite != null) {
            requete.setParameter("severite", severite);
        }
        return requete.getSingleResult();
    }

    public Map<SeveriteAlerte, Long> compterParSeverite() {
        List<Object[]> resultats = entityManager.createQuery(
                        "SELECT a.severite, COUNT(a) FROM Alerte a GROUP BY a.severite",
                        Object[].class)
                .getResultList();
        Map<SeveriteAlerte, Long> statistiques = new EnumMap<>(SeveriteAlerte.class);
        for (Object[] ligne : resultats) {
            statistiques.put((SeveriteAlerte) ligne[0], (Long) ligne[1]);
        }
        return statistiques;
    }

    public long compterParRegle(Long regleId) {
        Objects.requireNonNull(regleId, "L'identifiant de la règle est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(a) FROM Alerte a WHERE a.regle.id = :regleId",
                        Long.class)
                .setParameter("regleId", regleId)
                .getSingleResult();
    }

    public boolean existeAlertePourLog(Long regleId, String idLogGraylog) {
        Objects.requireNonNull(regleId, "L'identifiant de la règle est obligatoire.");
        Objects.requireNonNull(idLogGraylog, "L'identifiant du log Graylog est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(a) FROM Alerte a JOIN a.identifiantsLogsGraylog l "
                                + "WHERE a.regle.id = :regleId AND l = :idLog",
                        Long.class)
                .setParameter("regleId", regleId)
                .setParameter("idLog", idLogGraylog)
                .getSingleResult() > 0;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Alerte enregistrer(Alerte alerte) {
        Objects.requireNonNull(alerte, "L'alerte est obligatoire.");
        entityManager.persist(alerte);
        return alerte;
    }
}
