package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.RegleDetection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

// Gère la persistance et la recherche des règles de détection.
@ApplicationScoped
public class RegleDetectionRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<RegleDetection> trouverParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(RegleDetection.class, id));
    }

    public List<RegleDetection> trouverTous() {
        return entityManager.createQuery(
                        "SELECT r FROM RegleDetection r JOIN FETCH r.creePar ORDER BY r.nom",
                        RegleDetection.class)
                .getResultList();
    }

    public List<RegleDetection> trouverActives() {
        return entityManager.createQuery(
                        "SELECT r FROM RegleDetection r WHERE r.active = true ORDER BY r.id",
                        RegleDetection.class)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public RegleDetection enregistrer(RegleDetection regle) {
        Objects.requireNonNull(regle, "La règle de détection est obligatoire.");
        entityManager.persist(regle);
        return regle;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void supprimer(RegleDetection regle) {
        Objects.requireNonNull(regle, "La règle de détection est obligatoire.");
        // Suppose une entité gérée par le contexte de persistance.
        entityManager.remove(regle);
    }
}
