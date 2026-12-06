package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.Systeme;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

// Les noms d'hôte sont stockés en minuscules : les recherches les normalisent.
@ApplicationScoped
public class SystemeRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Systeme> trouverParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Systeme.class, id));
    }

    public Optional<Systeme> trouverParNomHote(String nomHote) {
        String hote = normaliser(nomHote, "Le nom d'hôte est obligatoire.");
        return entityManager.createQuery(
                        "SELECT s FROM Systeme s WHERE s.nomHote = :nomHote", Systeme.class)
                .setParameter("nomHote", hote)
                .getResultList()
                .stream()
                .findFirst();
    }

    public Optional<Systeme> trouverParSource(String source) {
        String sourceNormalisee = normaliser(source, "La source est obligatoire.");
        return entityManager.createQuery(
                        "SELECT s FROM Systeme s WHERE s.nomHote = :source OR LOWER(s.adresseIP) = :source",
                        Systeme.class)
                .setParameter("source", sourceNormalisee)
                .getResultList()
                .stream()
                .findFirst();
    }

    public boolean existeParNomHote(String nomHote) {
        String hote = normaliser(nomHote, "Le nom d'hôte est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(s) FROM Systeme s WHERE s.nomHote = :nomHote", Long.class)
                .setParameter("nomHote", hote)
                .getSingleResult() > 0;
    }

    public List<Systeme> trouverTous() {
        return entityManager.createQuery(
                        "SELECT s FROM Systeme s ORDER BY s.nom", Systeme.class)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Systeme enregistrer(Systeme systeme) {
        Objects.requireNonNull(systeme, "Le système est obligatoire.");
        entityManager.persist(systeme);
        return systeme;
    }

    private static String normaliser(String valeur, String messageSiNul) {
        return Objects.requireNonNull(valeur, messageSiNul)
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
