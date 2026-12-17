package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.AttributionPermission;
import com.securewatch.securewatch.entity.Role;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Subgraph;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Les codes sont stockés en majuscules : l'appelant doit les fournir tels quels.
 */
@ApplicationScoped
public class RoleRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Role> trouverParId(Long id){
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Role.class, id));
    }

    public Optional<Role> trouverParCode(String code){
        Objects.requireNonNull(code, "Le code est obligatoire.");
        return entityManager.createQuery("SELECT r from Role r WHERE r.code = :code",Role.class)
                .setParameter("code", code)
                .getResultList()
                .stream()
                .findFirst();
    }

    public List<Role> trouverTous(){
        return entityManager.createQuery("SELECT r from Role r order by r.code", Role.class)
                .getResultList();
    }

    public boolean existeParCode(String code){
        Objects.requireNonNull(code, "Le code est obligatoire.");
        return entityManager.createQuery("SELECT COUNT(r) FROM Role r WHERE r.code = :code", Long.class)
                .setParameter("code", code)
                .getSingleResult() > 0;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Role enregistrer(Role role){
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        entityManager.persist(role);
        return role;
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public void supprimer(Role role) {
        Objects.requireNonNull(role, "Le rôle est obligatoire.");
        // Suppose une entité gérée par le contexte de persistance.
        entityManager.remove(role);
    }

    public Optional<Role> trouverAvecPermissionsParId(Long id){
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        EntityGraph<Role> graph = entityManager.createEntityGraph(Role.class);
        Subgraph<AttributionPermission> sousGraphePermissions =
                graph.addSubgraph("attributionPermissions", AttributionPermission.class);
        sousGraphePermissions.addAttributeNodes("permission");

        return entityManager.createQuery("SELECT r FROM Role r WHERE r.id = :id", Role.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.loadgraph", graph)
                .getResultList()
                .stream()
                .findFirst();
    }

    public long compterUtilisateurs(Long roleId){
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        return entityManager.createQuery("SELECT COUNT(ar) FROM AttributionRole ar WHERE ar.role.id = :roleId", Long.class)
                .setParameter("roleId", roleId)
                .getSingleResult()
                .intValue();
    }
}
