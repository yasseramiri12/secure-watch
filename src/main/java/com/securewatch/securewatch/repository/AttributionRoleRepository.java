package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.AttributionRole;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

// Gère les attributions de rôles aux utilisateurs.
@ApplicationScoped
public class AttributionRoleRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    @Transactional(Transactional.TxType.MANDATORY)
    public AttributionRole enregistrer(AttributionRole attribution) {
        Objects.requireNonNull(attribution, "L'attribution de rôle est obligatoire.");
        entityManager.persist(attribution);
        return attribution;
    }

    public Optional<AttributionRole> trouver(Long utilisateurId, Long roleId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        return entityManager.createQuery(
                        "SELECT ar FROM AttributionRole ar JOIN FETCH ar.role "
                                + "WHERE ar.utilisateur.id = :utilisateurId AND ar.role.id = :roleId",
                        AttributionRole.class)
                .setParameter("utilisateurId", utilisateurId)
                .setParameter("roleId", roleId)
                .getResultList()
                .stream()
                .findFirst();
    }

    public boolean existe(Long utilisateurId, Long roleId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(ar) FROM AttributionRole ar "
                                + "WHERE ar.utilisateur.id = :utilisateurId AND ar.role.id = :roleId",
                        Long.class)
                .setParameter("utilisateurId", utilisateurId)
                .setParameter("roleId", roleId)
                .getSingleResult() > 0;
    }

    public List<AttributionRole> trouverParUtilisateur(Long utilisateurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        return entityManager.createQuery(
                        "SELECT ar FROM AttributionRole ar JOIN FETCH ar.role "
                                + "WHERE ar.utilisateur.id = :utilisateurId ORDER BY ar.role.code",
                        AttributionRole.class)
                .setParameter("utilisateurId", utilisateurId)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public boolean supprimer(Long utilisateurId, Long roleId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        return entityManager.createQuery(
                        "DELETE FROM AttributionRole ar "
                                + "WHERE ar.utilisateur.id = :utilisateurId AND ar.role.id = :roleId")
                .setParameter("utilisateurId", utilisateurId)
                .setParameter("roleId", roleId)
                .executeUpdate() > 0;
    }

    public long compterUtilisateursActifsParCodeRole(String codeRole) {
        Objects.requireNonNull(codeRole, "Le code du rôle est obligatoire.");
        return entityManager.createQuery(
                        "SELECT COUNT(ar) FROM AttributionRole ar "
                                + "WHERE ar.role.code = :codeRole AND ar.utilisateur.actif = true",
                        Long.class)
                .setParameter("codeRole", codeRole)
                .getSingleResult();
    }
}
