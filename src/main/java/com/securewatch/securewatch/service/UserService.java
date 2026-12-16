package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.PermissionDto;
import com.securewatch.securewatch.dto.RoleDto;
import com.securewatch.securewatch.dto.UtilisateurDto;
import com.securewatch.securewatch.entity.AttributionPermission;
import com.securewatch.securewatch.entity.AttributionRole;
import com.securewatch.securewatch.entity.Permission;
import com.securewatch.securewatch.entity.Role;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.exception.RegleMetierException;
import com.securewatch.securewatch.repository.AttributionRoleRepository;
import com.securewatch.securewatch.repository.PermissionRepository;
import com.securewatch.securewatch.repository.RoleRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import com.securewatch.securewatch.security.CodesRoles;
import com.securewatch.securewatch.security.HachageMotDePasse;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.PermissionsModifiees;
import com.securewatch.securewatch.security.PolitiqueMotDePasse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

@ApplicationScoped
@Transactional
public class UserService {

    private static final Logger LOGGER = Logger.getLogger(UserService.class.getName());

    // À déplacer ultérieurement vers la configuration externe.
    private static final int MAX_TENTATIVES = 5;
    private static final Duration DUREE_VERROUILLAGE = Duration.ofMinutes(15);

    private static final Pattern FORMAT_CODE_ROLE = Pattern.compile("^[A-Z][A-Z0-9_]{2,49}$");

    @Inject
    private UtilisateurRepository utilisateurRepository;

    @Inject
    private RoleRepository roleRepository;

    @Inject
    private PermissionRepository permissionRepository;

    @Inject
    private AttributionRoleRepository attributionRoleRepository;

    @Inject
    private HachageMotDePasse hachageMotDePasse;

    @Inject
    private Event<PermissionsModifiees> permissionsModifieesEvent;

    public Optional<UtilisateurDto> authentifier(String nomUtilisateur, char[] motDePasse) {
        try {
            if (nomUtilisateur == null || nomUtilisateur.isBlank() || motDePasse == null) {
                return Optional.empty();
            }

            Optional<Utilisateur> optUtilisateur = utilisateurRepository.trouverParNomUtilisateur(nomUtilisateur);
            if (optUtilisateur.isEmpty()) {
                return Optional.empty();
            }

            Utilisateur utilisateur = optUtilisateur.get();
            if (!utilisateur.isActif() || utilisateur.estVerrouille()) {
                return Optional.empty();
            }

            if (!hachageMotDePasse.verifier(motDePasse, utilisateur.getMotDePasseHache())) {
                // Ne pas lever d'exception sur mot de passe erroné : cela annulerait la transaction et perdrait le compteur d'échecs.
                utilisateur.enregistrerEchecConnexion(MAX_TENTATIVES, DUREE_VERROUILLAGE);
                return Optional.empty();
            }

            utilisateur.enregistrerConnexionReussie();
            return Optional.of(versDto(utilisateur));
        } finally {
            if (motDePasse != null) {
                Arrays.fill(motDePasse, '\0');
            }
        }
    }

    public List<UtilisateurDto> consulterUtilisateurs() {
        return utilisateurRepository.trouverTous().stream()
                .map(this::versDto)
                .toList();
    }

    public UtilisateurDto consulterUtilisateur(Long id) {
        Objects.requireNonNull(id, "L'identifiant de l'utilisateur est obligatoire.");
        return versDto(chargerUtilisateur(id, "Utilisateur introuvable."));
    }

    public UtilisateurDto creerUtilisateur(String nomUtilisateur, String email, String nom, String prenom,
                                           char[] motDePasse, Collection<String> codesRoles, Long auteurId) {
        try {
            Objects.requireNonNull(nomUtilisateur, "Le nom d'utilisateur est obligatoire.");
            Objects.requireNonNull(email, "L'email est obligatoire.");
            Objects.requireNonNull(nom, "Le nom est obligatoire.");
            Objects.requireNonNull(prenom, "Le prénom est obligatoire.");
            Objects.requireNonNull(codesRoles, "Les rôles sont obligatoires.");
            Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");
            PolitiqueMotDePasse.valider(motDePasse);

            Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");

            if (utilisateurRepository.existeParNomUtilisateur(nomUtilisateur)) {
                throw new ConflitException("Ce nom d'utilisateur est déjà utilisé.");
            }
            if (utilisateurRepository.existeParEmail(email)) {
                throw new ConflitException("Cette adresse email est déjà utilisée.");
            }

            Set<String> codesUniques = new LinkedHashSet<>();
            for (String code : codesRoles) {
                Objects.requireNonNull(code, "Un code de rôle ne peut pas être nul.");
                codesUniques.add(code);
            }

            List<Role> roles = new ArrayList<>();
            List<String> rolesInconnus = new ArrayList<>();
            Set<String> permissionsRequises = new HashSet<>();

            for (String codeRole : codesUniques) {
                Optional<Role> optRole = roleRepository.trouverParCode(codeRole);
                if (optRole.isEmpty()) {
                    rolesInconnus.add(codeRole);
                } else {
                    Role roleCharge = roleRepository.trouverAvecPermissionsParId(optRole.get().getId())
                            .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));
                    roles.add(roleCharge);
                    for (AttributionPermission ap : roleCharge.getAttributionPermissions()) {
                        permissionsRequises.add(ap.getPermission().getCode());
                    }
                }
            }
            if (!rolesInconnus.isEmpty()) {
                throw new EntiteIntrouvableException(
                        "Rôles introuvables : " + String.join(", ", rolesInconnus));
            }

            verifierPeutAccorder(auteurId, permissionsRequises);

            String hachage = hachageMotDePasse.hacher(motDePasse);
            Utilisateur utilisateur = new Utilisateur(nomUtilisateur, hachage, nom, prenom, email, true);
            utilisateurRepository.enregistrer(utilisateur);

            for (Role role : roles) {
                attributionRoleRepository.enregistrer(new AttributionRole(role, utilisateur, auteur));
            }

            permissionsModifieesEvent.fire(new PermissionsModifiees(utilisateur.getId()));
            journaliser(auteurId, "CREER_UTILISATEUR", String.valueOf(utilisateur.getId()));
            return versDto(utilisateur);
        } finally {
            if (motDePasse != null) {
                Arrays.fill(motDePasse, '\0');
            }
        }
    }

    public UtilisateurDto modifierProfil(Long utilisateurId, String nom, String prenom, String email) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(nom, "Le nom est obligatoire.");
        Objects.requireNonNull(prenom, "Le prénom est obligatoire.");
        Objects.requireNonNull(email, "L'email est obligatoire.");
        if (nom.isBlank() || prenom.isBlank()) {
            throw new IllegalArgumentException("Le nom et le prénom ne peuvent pas être vides.");
        }

        Utilisateur utilisateur = chargerUtilisateur(utilisateurId, "Utilisateur introuvable.");
        Optional<Utilisateur> existantParEmail = utilisateurRepository.trouverParEmail(email);
        if (existantParEmail.isPresent() && !existantParEmail.get().getId().equals(utilisateurId)) {
            throw new ConflitException("Cette adresse email est déjà utilisée.");
        }

        utilisateur.setNom(nom);
        utilisateur.setPrenom(prenom);
        utilisateur.modifierEmail(email);

        journaliser(utilisateurId, "MODIFIER_PROFIL", String.valueOf(utilisateurId));
        return versDto(utilisateur);
    }

    public void changerMotDePasse(Long utilisateurId, char[] ancien, char[] nouveau) {
        try {
            Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
            Objects.requireNonNull(ancien, "Le mot de passe actuel est obligatoire.");
            PolitiqueMotDePasse.valider(nouveau);

            Utilisateur utilisateur = chargerUtilisateur(utilisateurId, "Utilisateur introuvable.");
            if (!hachageMotDePasse.verifier(ancien, utilisateur.getMotDePasseHache())) {
                throw new RegleMetierException("Mot de passe actuel incorrect.");
            }

            utilisateur.changerMotDePasseHache(hachageMotDePasse.hacher(nouveau));
            journaliser(utilisateurId, "CHANGER_MOT_DE_PASSE", String.valueOf(utilisateurId));
        } finally {
            if (ancien != null) {
                Arrays.fill(ancien, '\0');
            }
            if (nouveau != null) {
                Arrays.fill(nouveau, '\0');
            }
        }
    }

    public void desactiverUtilisateur(Long id, Long auteurId) {
        Objects.requireNonNull(id, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        chargerUtilisateur(auteurId, "Auteur introuvable.");
        if (id.equals(auteurId)) {
            throw new RegleMetierException("Vous ne pouvez pas désactiver votre propre compte.");
        }

        Utilisateur utilisateur = chargerUtilisateur(id, "Utilisateur introuvable.");
        if (utilisateur.isActif() && possedeRole(id, CodesRoles.ADMIN)
                && attributionRoleRepository.compterUtilisateursActifsParCodeRole(CodesRoles.ADMIN) <= 1) {
            throw new RegleMetierException("Impossible de désactiver le dernier administrateur.");
        }

        utilisateur.desactiver();
        permissionsModifieesEvent.fire(new PermissionsModifiees(id));
        journaliser(auteurId, "DESACTIVER_UTILISATEUR", String.valueOf(id));
    }

    public void activerUtilisateur(Long id) {
        Objects.requireNonNull(id, "L'identifiant de l'utilisateur est obligatoire.");
        Utilisateur utilisateur = chargerUtilisateur(id, "Utilisateur introuvable.");
        utilisateur.activer();
        permissionsModifieesEvent.fire(new PermissionsModifiees(id));
        journaliser(null, "ACTIVER_UTILISATEUR", String.valueOf(id));
    }

    public void attribuerRole(Long utilisateurId, String codeRole, Long auteurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(codeRole, "Le code du rôle est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        if (utilisateurId.equals(auteurId)) {
            throw new RegleMetierException("Vous ne pouvez pas modifier vos propres rôles.");
        }

        Utilisateur utilisateur = chargerUtilisateur(utilisateurId, "Utilisateur introuvable.");
        Role roleBase = roleRepository.trouverParCode(codeRole)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));
        Role role = roleRepository.trouverAvecPermissionsParId(roleBase.getId())
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));

        if (attributionRoleRepository.existe(utilisateurId, role.getId())) {
            throw new ConflitException("L'utilisateur possède déjà ce rôle.");
        }

        Set<String> codesPermissions = new HashSet<>();
        for (AttributionPermission ap : role.getAttributionPermissions()) {
            codesPermissions.add(ap.getPermission().getCode());
        }
        verifierPeutAccorder(auteurId, codesPermissions);

        attributionRoleRepository.enregistrer(new AttributionRole(role, utilisateur, auteur));
        permissionsModifieesEvent.fire(new PermissionsModifiees(utilisateurId));
        journaliser(auteurId, "ATTRIBUER_ROLE", utilisateurId + ":" + codeRole);
    }

    public void retirerRole(Long utilisateurId, String codeRole, Long auteurId) {
        Objects.requireNonNull(utilisateurId, "L'identifiant de l'utilisateur est obligatoire.");
        Objects.requireNonNull(codeRole, "Le code du rôle est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        chargerUtilisateur(auteurId, "Auteur introuvable.");
        if (utilisateurId.equals(auteurId)) {
            throw new RegleMetierException("Vous ne pouvez pas modifier vos propres rôles.");
        }

        Utilisateur utilisateur = chargerUtilisateur(utilisateurId, "Utilisateur introuvable.");
        Role role = roleRepository.trouverParCode(codeRole)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));

        if (attributionRoleRepository.trouver(utilisateurId, role.getId()).isEmpty()) {
            throw new EntiteIntrouvableException("L'utilisateur ne possède pas ce rôle.");
        }

        if (CodesRoles.ADMIN.equals(role.getCode()) && utilisateur.isActif()
                && attributionRoleRepository.compterUtilisateursActifsParCodeRole(CodesRoles.ADMIN) <= 1) {
            throw new RegleMetierException("Impossible de retirer le rôle du dernier administrateur.");
        }

        attributionRoleRepository.supprimer(utilisateurId, role.getId());
        permissionsModifieesEvent.fire(new PermissionsModifiees(utilisateurId));
        journaliser(auteurId, "RETIRER_ROLE", utilisateurId + ":" + codeRole);
    }

    public List<RoleDto> consulterRoles() {
        return roleRepository.trouverTous().stream()
                .map(this::versDto)
                .toList();
    }

    public List<PermissionDto> consulterPermissions() {
        return permissionRepository.trouverTous().stream()
                .map(this::versDto)
                .toList();
    }

    public RoleDto creerRole(String code, String libelle, String description, Long auteurId) {
        Objects.requireNonNull(code, "Le code du rôle est obligatoire.");
        Objects.requireNonNull(libelle, "Le libellé du rôle est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        if (!FORMAT_CODE_ROLE.matcher(code).matches()) {
            throw new IllegalArgumentException(
                    "Le code du rôle doit respecter le format ^[A-Z][A-Z0-9_]{2,49}$.");
        }
        if (libelle.isBlank()) {
            throw new IllegalArgumentException("Le libellé du rôle ne peut pas être vide.");
        }

        chargerUtilisateur(auteurId, "Auteur introuvable.");

        if (roleRepository.existeParCode(code)) {
            throw new ConflitException("Ce code de rôle existe déjà.");
        }

        Role role = roleRepository.enregistrer(new Role(code, libelle.trim(), description, false));
        journaliser(auteurId, "CREER_ROLE", code);
        return versDto(role);
    }

    public RoleDto modifierRole(Long roleId, String libelle, String description) {
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        Objects.requireNonNull(libelle, "Le libellé du rôle est obligatoire.");
        if (libelle.isBlank()) {
            throw new IllegalArgumentException("Le libellé du rôle ne peut pas être vide.");
        }

        Role role = roleRepository.trouverAvecPermissionsParId(roleId)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));

        role.setLibelle(libelle.trim());
        role.setDescription(description);

        journaliser(null, "MODIFIER_ROLE", String.valueOf(roleId));
        return versDto(role);
    }

    public void supprimerRole(Long roleId) {
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        Role role = roleRepository.trouverParId(roleId)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));

        if (role.isRoleSysteme()) {
            throw new RegleMetierException("Un rôle système ne peut pas être supprimé.");
        }
        if (roleRepository.compterUtilisateurs(roleId) > 0) {
            throw new ConflitException("Ce rôle est encore attribué à des utilisateurs.");
        }

        roleRepository.supprimer(role);
        permissionsModifieesEvent.fire(new PermissionsModifiees(null));
        journaliser(null, "SUPPRIMER_ROLE", String.valueOf(roleId));
    }

    public RoleDto definirPermissions(Long roleId, Collection<String> codesPermissions, Long auteurId) {
        Objects.requireNonNull(roleId, "L'identifiant du rôle est obligatoire.");
        Objects.requireNonNull(codesPermissions, "Les codes de permissions sont obligatoires.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        Role role = roleRepository.trouverAvecPermissionsParId(roleId)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle introuvable."));

        Set<String> codesDemandes = new LinkedHashSet<>();
        for (String code : codesPermissions) {
            Objects.requireNonNull(code, "Un code de permission ne peut pas être nul.");
            codesDemandes.add(code);
        }

        List<Permission> permissionsDemandees = permissionRepository.trouverParCodes(codesDemandes);
        Set<String> codesTrouves = new HashSet<>();
        for (Permission permission : permissionsDemandees) {
            codesTrouves.add(permission.getCode());
        }

        List<String> codesInconnus = new ArrayList<>();
        for (String codeDemande : codesDemandes) {
            if (!codesTrouves.contains(codeDemande)) {
                codesInconnus.add(codeDemande);
            }
        }
        if (!codesInconnus.isEmpty()) {
            throw new EntiteIntrouvableException(
                    "Permissions introuvables : " + String.join(", ", codesInconnus));
        }

        Set<String> codesActuels = new HashSet<>();
        List<Permission> permissionsARetirer = new ArrayList<>();
        for (AttributionPermission ap : role.getAttributionPermissions()) {
            Permission permission = ap.getPermission();
            codesActuels.add(permission.getCode());
            if (!codesDemandes.contains(permission.getCode())) {
                permissionsARetirer.add(permission);
            }
        }

        Set<String> codesAAjouter = new HashSet<>(codesDemandes);
        codesAAjouter.removeAll(codesActuels);

        if (!codesAAjouter.isEmpty()) {
            verifierPeutAccorder(auteurId, codesAAjouter);
        }

        if (CodesRoles.ADMIN.equals(role.getCode())
                && (!codesDemandes.contains(Permissions.ROLE_MANAGE)
                || !codesDemandes.contains(Permissions.USER_ROLE_ASSIGN))) {
            throw new RegleMetierException("Le rôle ADMIN doit conserver la gestion des rôles.");
        }

        for (Permission permission : permissionsARetirer) {
            role.retirerPermission(permission);
        }
        for (Permission permission : permissionsDemandees) {
            if (codesAAjouter.contains(permission.getCode())) {
                role.ajouterPermission(permission, auteur);
            }
        }

        permissionsModifieesEvent.fire(new PermissionsModifiees(null));
        journaliser(auteurId, "DEFINIR_PERMISSIONS", String.valueOf(roleId));
        return versDto(role);
    }

    private Utilisateur chargerUtilisateur(Long id, String message) {
        return utilisateurRepository.trouverParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException(message));
    }

    private boolean possedeRole(Long utilisateurId, String codeRole) {
        return attributionRoleRepository.trouverParUtilisateur(utilisateurId).stream()
                .anyMatch(ar -> codeRole.equals(ar.getRole().getCode()));
    }

    private void verifierPeutAccorder(Long auteurId, Collection<String> codesPermissions) {
        if (codesPermissions.isEmpty()) {
            return;
        }
        Set<String> permissionsAuteur = new HashSet<>(utilisateurRepository.trouverCodesPermissions(auteurId));
        if (!permissionsAuteur.containsAll(codesPermissions)) {
            throw new RegleMetierException("Vous ne pouvez accorder que des permissions que vous possédez.");
        }
    }

    private UtilisateurDto versDto(Utilisateur utilisateur) {
        List<String> roles = utilisateurRepository.trouverRoles(utilisateur.getId()).stream()
                .map(Role::getCode)
                .sorted()
                .toList();
        return new UtilisateurDto(
                utilisateur.getId(),
                utilisateur.getNomUtilisateur(),
                utilisateur.getNom(),
                utilisateur.getPrenom(),
                utilisateur.getEmail(),
                utilisateur.isActif(),
                utilisateur.getDerniereConnexion(),
                roles
        );
    }

    private RoleDto versDto(Role role) {
        List<String> permissions = role.getAttributionPermissions().stream()
                .map(ap -> ap.getPermission().getCode())
                .sorted()
                .toList();
        return new RoleDto(
                role.getId(),
                role.getCode(),
                role.getLibelle(),
                role.getDescription(),
                role.isRoleSysteme(),
                permissions
        );
    }

    private PermissionDto versDto(Permission permission) {
        return new PermissionDto(
                permission.getId(),
                permission.getCode(),
                permission.getDescription(),
                permission.getCategorie()
        );
    }

    private void journaliser(Long auteurId, String action, String cible) {
        LOGGER.log(Level.INFO, "acteur={0} action={1} cible={2}",
                new Object[]{auteurId, action, cible});
    }
}
