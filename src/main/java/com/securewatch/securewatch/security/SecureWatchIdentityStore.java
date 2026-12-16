package com.securewatch.securewatch.security;

import com.securewatch.securewatch.dto.UtilisateurDto;
import com.securewatch.securewatch.service.UserService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.credential.Credential;
import jakarta.security.enterprise.credential.UsernamePasswordCredential;
import jakarta.security.enterprise.identitystore.CredentialValidationResult;
import jakarta.security.enterprise.identitystore.IdentityStore;

import java.util.Optional;
import java.util.Set;

@ApplicationScoped
public class SecureWatchIdentityStore implements IdentityStore {

    @Inject
    private UserService userService;

    @Inject
    private PermissionCache permissionCache;

    @Override
    public CredentialValidationResult validate(Credential credential) {
        if (credential instanceof UsernamePasswordCredential upc) {
            Optional<UtilisateurDto> utilisateur = userService.authentifier(
                    upc.getCaller(),
                    upc.getPassword().getValue());
            if (utilisateur.isPresent()) {
                UtilisateurDto dto = utilisateur.get();
                Set<String> permissions = permissionCache.obtenirPermissions(dto.id());
                return new CredentialValidationResult(
                        new SecureWatchPrincipal(dto.id(), dto.nomUtilisateur()),
                        permissions);
            }
            return CredentialValidationResult.INVALID_RESULT;
        }
        return CredentialValidationResult.NOT_VALIDATED_RESULT;
    }
}
