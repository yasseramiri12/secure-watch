package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.CollecteCheckpoint;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.Objects;
import java.util.Optional;

// Gère la persistance du curseur de collecte incrémentale Graylog.
@ApplicationScoped
public class CollecteCheckpointRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<CollecteCheckpoint> trouverParCleFlux(String cleFlux) {
        Objects.requireNonNull(cleFlux, "La clé du flux est obligatoire.");
        return entityManager.createQuery(
                        "SELECT c FROM CollecteCheckpoint c WHERE c.cleFlux = :cleFlux",
                        CollecteCheckpoint.class)
                .setParameter("cleFlux", cleFlux)
                .getResultList()
                .stream()
                .findFirst();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public CollecteCheckpoint enregistrer(CollecteCheckpoint checkpoint) {
        Objects.requireNonNull(checkpoint, "Le point de contrôle est obligatoire.");
        entityManager.persist(checkpoint);
        return checkpoint;
    }
}
