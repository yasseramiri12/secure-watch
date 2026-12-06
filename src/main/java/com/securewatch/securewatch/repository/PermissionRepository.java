package com.securewatch.securewatch.repository;

import com.securewatch.securewatch.entity.Permission;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Les codes sont stockés en majuscules : l'appelant doit les fournir tels quels.
 */
@ApplicationScoped
public class PermissionRepository {

    @PersistenceContext(unitName = "SecureWatchPU")
    private EntityManager entityManager;

    public Optional<Permission> trouverParId(Long id){
        Objects.requireNonNull(id, "L'identifiant est obligatoire.");
        return Optional.ofNullable(entityManager.find(Permission.class, id));
    }

    public Optional<Permission> trouverParCode(String code){
        Objects.requireNonNull(code, "Le code est obligatoire.");
        return entityManager.createQuery("SELECT p from Permission p WHERE p.code = :code",Permission.class)
                .setParameter("code", code)
                .getResultList()
                .stream()
                .findFirst();
    }

    public List<Permission> trouverTous(){
        return entityManager.createQuery("SELECT p from Permission p order by p.categorie, p.code",
                Permission.class)
                .getResultList();
    }

    public List<Permission> trouverParCodes(Collection<String> codes){
        Objects.requireNonNull(codes, "La collection de codes est obligatoire.");
        if (codes.isEmpty()){
            return List.of();
        }
        return entityManager.createQuery("SELECT p FROM Permission p WHERE p.code IN :codes", Permission.class)
                .setParameter("codes", codes)
                .getResultList();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public Permission enregistrer(Permission permission){
        Objects.requireNonNull(permission, "La permission est obligatoire.");
        entityManager.persist(permission);
        return permission;
    }

    public boolean existeParCode(String code){
        Objects.requireNonNull(code, "Le code est obligatoire.");
        return entityManager.createQuery("SELECT COUNT(p) FROM Permission p WHERE p.code = :code", Long.class)
                .setParameter("code", code)
                .getSingleResult() > 0;
    }


}
