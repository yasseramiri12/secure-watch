package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.Role;
import com.securewatch.securewatch.entity.Utilisateur;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

// Le nom d'utilisateur et l'email sont stockés en minuscules : les recherches les normalisent.
@ApplicationScoped
public class UtilisateurRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Utilisateur> trouverParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Utilisateur.class, id));
    }

    public Optional<Utilisateur> trouverParNomUtilisateur(String nomUtilisateur) {
        String nom = normaliser(nomUtilisateur, "Le nom d'utilisateur est obligatoire.");
        return entityManager.createQuery(
                        "SELECT u FROM Utilisateur u WHERE u.nomUtilisateur = :nom", Utilisateur.class)
                .setParameter("nom", nom)
                .getResultList()
                .stream()
                .findFirst();
    }

    public Optional<Utilisateur> trouverParEmail(String email) {
        String adresse = normaliser(email, "L'email est obligatoire.");
        return entityManager.createQuery(
                        "SELECT u FROM Utilisateur u WHERE u.email = :email", Utilisateur.class)
                .setParameter("email", adresse)
                .getResultList()
                .stream()
                .findFirst();
    }

    public boolean existeParNomUtilisateur(String nomUtilisateur) {
        String nom = normaliser(nomUtilisateur, "Le nom d'utilisateur est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(u) FROM Utilisateur u WHERE u.nomUtilisateur = :nom", Long.class)
                .setParameter("nom", nom)
                .getSingleResult() > 0;
    }

    public boolean existeParEmail(String email) {
        String adresse = normaliser(email, "L'email est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(u) FROM Utilisateur u WHERE u.email = :email", Long.class)
                .setParameter("email", adresse)
                .getSingleResult() > 0;
    }

    public List<Utilisateur> trouverTous() {
        return entityManager.createQuery(
                        "SELECT u FROM Utilisateur u ORDER BY u.nom, u.prenom", Utilisateur.class)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Utilisateur enregistrer(Utilisateur utilisateur) {
        Objects.requireNonNull(utilisateur, "L'utilisateur est obligatoire.");
        entityManager.persist(utilisateur);
        return utilisateur;
    }

    public List<Role> trouverRoles(Long utilisateurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        return entityManager.createQuery(
                        "SELECT r FROM AttributionRole ar JOIN ar.role r "
                                + "WHERE ar.utilisateur.id = :utilisateurId ORDER BY r.code", Role.class)
                .setParameter("utilisateurId", utilisateurId)
                .getResultList();
    }

    public List<String> trouverCodesPermissions(Long utilisateurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        return entityManager.createQuery(
                        "SELECT DISTINCT p.code FROM AttributionRole ar "
                                + "JOIN ar.role r "
                                + "JOIN r.attributionPermissions ap "
                                + "JOIN ap.permission p "
                                + "WHERE ar.utilisateur.id = :utilisateurId", String.class)
                .setParameter("utilisateurId", utilisateurId)
                .getResultList();
    }

    private static String normaliser(String valeur, String messageSiNul) {
        return Objects.requireNonNull(valeur, messageSiNul)
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}