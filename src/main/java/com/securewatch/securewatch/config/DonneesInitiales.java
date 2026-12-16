package com.securewatch.securewatch.config;

import com.securewatch.securewatch.entity.AttributionRole;
import com.securewatch.securewatch.entity.Permission;
import com.securewatch.securewatch.entity.Role;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.repository.AttributionRoleRepository;
import com.securewatch.securewatch.repository.PermissionRepository;
import com.securewatch.securewatch.repository.RoleRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import com.securewatch.securewatch.security.CodesRoles;
import com.securewatch.securewatch.security.HachageMotDePasse;
import com.securewatch.securewatch.security.Permissions;
import com.securewatch.securewatch.security.PolitiqueMotDePasse;
import jakarta.annotation.PostConstruct;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@Singleton
@Startup
public class DonneesInitiales {

    private static final Logger LOGGER = Logger.getLogger(DonneesInitiales.class.getName());

    private static final String ENV_ADMIN_PASSWORD = "SECUREWATCH_ADMIN_PASSWORD";
    private static final String ENV_ADMIN_USERNAME = "SECUREWATCH_ADMIN_USERNAME";
    private static final String ENV_ADMIN_EMAIL = "SECUREWATCH_ADMIN_EMAIL";
    private static final String DEFAUT_ADMIN_USERNAME = "admin";
    private static final String DEFAUT_ADMIN_EMAIL = "admin@securewatch.local";

    private record DefinitionPermission(String code, String description, String categorie) {}

    private record DefinitionRole(String code, String libelle, String description, List<String> permissions) {}

    private static final List<DefinitionPermission> CATALOGUE_PERMISSIONS = List.of(
            new DefinitionPermission(Permissions.USER_READ, "Consulter les utilisateurs", "UTILISATEUR"),
            new DefinitionPermission(Permissions.USER_CREATE, "Créer un utilisateur", "UTILISATEUR"),
            new DefinitionPermission(Permissions.USER_UPDATE, "Modifier un utilisateur", "UTILISATEUR"),
            new DefinitionPermission(Permissions.USER_ROLE_ASSIGN, "Attribuer ou retirer des rôles à un utilisateur", "UTILISATEUR"),
            new DefinitionPermission(Permissions.ROLE_READ, "Consulter les rôles", "ROLE"),
            new DefinitionPermission(Permissions.ROLE_MANAGE, "Créer, modifier et supprimer des rôles", "ROLE"),
            new DefinitionPermission(Permissions.PERMISSION_READ, "Consulter les permissions", "ROLE"),
            new DefinitionPermission(Permissions.SYSTEM_READ, "Consulter les systèmes surveillés", "SYSTEME"),
            new DefinitionPermission(Permissions.SYSTEM_MANAGE, "Gérer les systèmes surveillés", "SYSTEME"),
            new DefinitionPermission(Permissions.LOG_READ, "Consulter les journaux d'événements", "LOG"),
            new DefinitionPermission(Permissions.ALERT_READ, "Consulter les alertes", "ALERTE"),
            new DefinitionPermission(Permissions.ALERT_ACKNOWLEDGE, "Prendre en charge ou acquitter une alerte", "ALERTE"),
            new DefinitionPermission(Permissions.INCIDENT_READ, "Consulter les incidents", "INCIDENT"),
            new DefinitionPermission(Permissions.INCIDENT_CREATE, "Créer un incident", "INCIDENT"),
            new DefinitionPermission(Permissions.INCIDENT_UPDATE, "Modifier le statut, la priorité et commenter un incident", "INCIDENT"),
            new DefinitionPermission(Permissions.INCIDENT_ASSIGN, "Assigner un incident à un analyste", "INCIDENT"),
            new DefinitionPermission(Permissions.INCIDENT_CLOSE, "Clôturer un incident", "INCIDENT"),
            new DefinitionPermission(Permissions.RULE_READ, "Consulter les règles de détection", "REGLE"),
            new DefinitionPermission(Permissions.RULE_CREATE, "Créer une règle de détection", "REGLE"),
            new DefinitionPermission(Permissions.RULE_UPDATE, "Modifier une règle de détection", "REGLE"),
            new DefinitionPermission(Permissions.RULE_DELETE, "Supprimer une règle de détection", "REGLE"),
            new DefinitionPermission(Permissions.STATS_READ, "Consulter les statistiques", "STATISTIQUE")
    );

    private static final List<DefinitionRole> ROLES_SYSTEME = List.of(
            new DefinitionRole(
                    CodesRoles.ADMIN,
                    "Administrateur",
                    "Accès complet à l'administration et aux fonctionnalités de SecureWatch.",
                    CATALOGUE_PERMISSIONS.stream().map(DefinitionPermission::code).toList()
            ),
            new DefinitionRole(
                    CodesRoles.SECURITY_ANALYST,
                    "Analyste de sécurité",
                    "Analyse des journaux, gestion des alertes et traitement des incidents.",
                    List.of(
                            Permissions.SYSTEM_READ,
                            Permissions.LOG_READ,
                            Permissions.ALERT_READ,
                            Permissions.ALERT_ACKNOWLEDGE,
                            Permissions.INCIDENT_READ,
                            Permissions.INCIDENT_CREATE,
                            Permissions.INCIDENT_UPDATE,
                            Permissions.RULE_READ
                    )
            ),
            new DefinitionRole(
                    CodesRoles.INCIDENT_MANAGER,
                    "Gestionnaire d'incidents",
                    "Coordination, assignation, clôture des incidents et suivi statistique.",
                    List.of(
                            Permissions.USER_READ,
                            Permissions.SYSTEM_READ,
                            Permissions.LOG_READ,
                            Permissions.ALERT_READ,
                            Permissions.INCIDENT_READ,
                            Permissions.INCIDENT_CREATE,
                            Permissions.INCIDENT_UPDATE,
                            Permissions.INCIDENT_ASSIGN,
                            Permissions.INCIDENT_CLOSE,
                            Permissions.RULE_READ,
                            Permissions.STATS_READ
                    )
            ),
            new DefinitionRole(
                    CodesRoles.VIEWER,
                    "Lecteur",
                    "Consultation en lecture seule des systèmes, alertes et incidents.",
                    List.of(
                            Permissions.SYSTEM_READ,
                            Permissions.ALERT_READ,
                            Permissions.INCIDENT_READ
                    )
            )
    );

    @Inject
    private PermissionRepository permissionRepository;

    @Inject
    private RoleRepository roleRepository;

    @Inject
    private UtilisateurRepository utilisateurRepository;

    @Inject
    private AttributionRoleRepository attributionRoleRepository;

    @Inject
    private HachageMotDePasse hachageMotDePasse;

    @PostConstruct
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void initialiser() {
        int permissionsCreees = initialiserPermissions();
        int rolesCrees = initialiserRoles();
        boolean adminCree = initialiserAdministrateur();

        LOGGER.log(Level.INFO,
                "Initialisation des données terminée : permissionsCreees={0}, rolesCrees={1}, adminCree={2}",
                new Object[]{permissionsCreees, rolesCrees, adminCree});
    }

    private int initialiserPermissions() {
        try {
            int creees = 0;
            for (DefinitionPermission def : CATALOGUE_PERMISSIONS) {
                if (!permissionRepository.existeParCode(def.code())) {
                    permissionRepository.enregistrer(
                            new Permission(def.code(), def.description(), def.categorie()));
                    creees++;
                }
            }
            return creees;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Échec de l''initialisation des permissions : {0}", e.getMessage());
            throw e;
        }
    }

    private int initialiserRoles() {
        try {
            Map<String, Permission> permissionsParCode = new LinkedHashMap<>();
            for (Permission permission : permissionRepository.trouverTous()) {
                permissionsParCode.put(permission.getCode(), permission);
            }

            int crees = 0;
            for (DefinitionRole def : ROLES_SYSTEME) {
                Optional<Role> roleExistant = roleRepository.trouverParCode(def.code());
                if (roleExistant.isEmpty()) {
                    Role nouveauRole = new Role(def.code(), def.libelle(), def.description(), true);
                    for (String codePermission : def.permissions()) {
                        Permission permission = permissionsParCode.get(codePermission);
                        if (permission != null) {
                            nouveauRole.ajouterPermission(permission, null);
                        }
                    }
                    roleRepository.enregistrer(nouveauRole);
                    crees++;
                } else if (CodesRoles.ADMIN.equals(def.code())) {
                    Role roleAdmin = roleRepository.trouverAvecPermissionsParId(roleExistant.get().getId())
                            .orElseThrow(() -> new IllegalStateException("Rôle ADMIN introuvable."));
                    for (DefinitionPermission defPerm : CATALOGUE_PERMISSIONS) {
                        Permission permission = permissionsParCode.get(defPerm.code());
                        if (permission != null) {
                            roleAdmin.ajouterPermission(permission, null);
                        }
                    }
                }
            }
            return crees;
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Échec de l''initialisation des rôles : {0}", e.getMessage());
            throw e;
        }
    }

    private boolean initialiserAdministrateur() {
        try {
            if (attributionRoleRepository.compterUtilisateursActifsParCodeRole(CodesRoles.ADMIN) > 0) {
                return false;
            }

            String nomUtilisateur = lireVariableOuDefaut(ENV_ADMIN_USERNAME, DEFAUT_ADMIN_USERNAME);
            if (utilisateurRepository.existeParNomUtilisateur(nomUtilisateur)) {
                return false;
            }

            String motDePasseEnv = System.getenv(ENV_ADMIN_PASSWORD);
            if (motDePasseEnv == null || motDePasseEnv.isEmpty()) {
                LOGGER.warning("Administrateur initial non créé : mot de passe absent ou non conforme.");
                return false;
            }

            char[] motDePasse = motDePasseEnv.toCharArray();
            try {
                try {
                    PolitiqueMotDePasse.valider(motDePasse);
                } catch (IllegalArgumentException e) {
                    LOGGER.warning("Administrateur initial non créé : mot de passe absent ou non conforme.");
                    return false;
                }

                String email = lireVariableOuDefaut(ENV_ADMIN_EMAIL, DEFAUT_ADMIN_EMAIL);
                String hachage = hachageMotDePasse.hacher(motDePasse);
                Utilisateur admin = new Utilisateur(
                        nomUtilisateur, hachage, "Administrateur", "SecureWatch", email, true);
                utilisateurRepository.enregistrer(admin);

                Role roleAdmin = roleRepository.trouverParCode(CodesRoles.ADMIN)
                        .orElseThrow(() -> new IllegalStateException("Rôle ADMIN introuvable."));
                attributionRoleRepository.enregistrer(new AttributionRole(roleAdmin, admin, null));
                return true;
            } finally {
                Arrays.fill(motDePasse, '\0');
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Échec de l''initialisation de l''administrateur : {0}", e.getMessage());
            throw e;
        }
    }

    private static String lireVariableOuDefaut(String nomVariable, String valeurParDefaut) {
        String valeur = System.getenv(nomVariable);
        return (valeur == null || valeur.isBlank()) ? valeurParDefaut : valeur.trim();
    }
}
