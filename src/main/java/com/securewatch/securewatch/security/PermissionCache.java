package com.securewatch.securewatch.security;

import com.securewatch.securewatch.repository.UtilisateurRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class PermissionCache {

    private final ConcurrentHashMap<Long, Set<String>> cache = new ConcurrentHashMap<>();

    @Inject
    private UtilisateurRepository utilisateurRepository;

    public Set<String> obtenirPermissions(Long utilisateurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        return cache.computeIfAbsent(
                utilisateurId,
                id -> Set.copyOf(utilisateurRepository.trouverCodesPermissions(id)));
    }

    public void surPermissionsModifiees(
            @Observes(during = TransactionPhase.AFTER_SUCCESS) PermissionsModifiees event) {
        if (event.utilisateurId() == null) {
            cache.clear();
        } else {
            cache.remove(event.utilisateurId());
        }
    }
}
