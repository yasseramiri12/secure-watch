package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.CommentaireDto;
import com.securewatch.securewatch.dto.HistoriqueIncidentDto;
import com.securewatch.securewatch.dto.IncidentDto;
import com.securewatch.securewatch.entity.Alerte;
import com.securewatch.securewatch.entity.Commentaire;
import com.securewatch.securewatch.entity.HistoriqueIncident;
import com.securewatch.securewatch.entity.Incident;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.enumeration.PrioriteIncident;
import com.securewatch.securewatch.enumeration.StatutIncident;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.repository.AlerteRepository;
import com.securewatch.securewatch.repository.IncidentRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ApplicationScoped
@Transactional
public class IncidentService {

    private static final DateTimeFormatter FORMAT_REFERENCE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Inject
    private IncidentRepository incidentRepository;

    @Inject
    private AlerteRepository alerteRepository;

    @Inject
    private UtilisateurRepository utilisateurRepository;

    public IncidentService() {
    }

    public IncidentService(IncidentRepository incidentRepository,
                           AlerteRepository alerteRepository,
                           UtilisateurRepository utilisateurRepository) {
        this.incidentRepository = incidentRepository;
        this.alerteRepository = alerteRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    public IncidentDto creerIncidentDepuisAlerte(Long alerteId, PrioriteIncident priorite, Long assigneAId) {
        Objects.requireNonNull(alerteId, "L'identifiant de l'alerte est obligatoire.");
        Objects.requireNonNull(priorite, "La priorité est obligatoire.");

        if (incidentRepository.existeParAlerte(alerteId)) {
            throw new ConflitException("Un incident existe déjà pour cette alerte.");
        }

        Alerte alerte = alerteRepository.trouverParId(alerteId)
                .orElseThrow(() -> new EntiteIntrouvableException("Alerte introuvable."));

        Utilisateur analyste = null;
        if (assigneAId != null) {
            analyste = chargerUtilisateur(assigneAId, "Analyste introuvable.");
        }

        Incident incident = creerIncidentInterne(alerte, priorite, analyste);
        return versDto(incident);
    }

    public Incident creerIncidentAutomatique(Alerte alerte, PrioriteIncident priorite) {
        Objects.requireNonNull(alerte, "L'alerte est obligatoire.");
        Objects.requireNonNull(priorite, "La priorité est obligatoire.");
        return creerIncidentInterne(alerte, priorite, null);
    }

    public void attribuerIncident(Long incidentId, Long analysteId, Long auteurId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        Objects.requireNonNull(analysteId, "L'identifiant de l'analyste est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Incident incident = chargerIncident(incidentId);
        Utilisateur analyste = chargerUtilisateur(analysteId, "Analyste introuvable.");
        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        incident.assigner(analyste, auteur);
    }

    public void modifierStatutIncident(Long incidentId, StatutIncident statut, Long auteurId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        Objects.requireNonNull(statut, "Le statut est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Incident incident = chargerIncident(incidentId);
        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        incident.changerStatut(statut, auteur);
    }

    public void definirPrioriteIncident(Long incidentId, PrioriteIncident priorite, Long auteurId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        Objects.requireNonNull(priorite, "La priorité est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Incident incident = chargerIncident(incidentId);
        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        incident.definirPriorite(priorite, auteur);
    }

    public CommentaireDto ajouterCommentaire(Long incidentId, String contenu, Long auteurId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        Objects.requireNonNull(contenu, "Le contenu est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Incident incident = chargerIncident(incidentId);
        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        Commentaire commentaire = incident.ajouterCommentaire(auteur, contenu);
        return versDto(commentaire);
    }

    public void cloturerIncident(Long incidentId, Long auteurId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        Objects.requireNonNull(auteurId, "L'identifiant de l'auteur est obligatoire.");

        Incident incident = chargerIncident(incidentId);
        Utilisateur auteur = chargerUtilisateur(auteurId, "Auteur introuvable.");
        incident.cloturer(auteur);
    }

    public List<IncidentDto> consulterIncidents(StatutIncident statut, int debut, int taille) {
        return incidentRepository.trouverRecents(statut, debut, taille).stream()
                .map(this::versDto)
                .toList();
    }

    public IncidentDto consulterIncident(Long incidentId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        return versDto(chargerIncident(incidentId));
    }

    public List<CommentaireDto> consulterCommentaires(Long incidentId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        chargerIncident(incidentId);
        return incidentRepository.trouverCommentaires(incidentId).stream()
                .map(this::versDto)
                .toList();
    }

    public List<HistoriqueIncidentDto> consulterHistoriqueIncident(Long incidentId) {
        Objects.requireNonNull(incidentId, "L'identifiant de l'incident est obligatoire.");
        chargerIncident(incidentId);
        return incidentRepository.trouverHistorique(incidentId).stream()
                .map(this::versDto)
                .toList();
    }

    public Map<StatutIncident, Long> obtenirStatistiquesIncidents() {
        return incidentRepository.compterParStatut();
    }

    private Incident creerIncidentInterne(Alerte alerte, PrioriteIncident priorite, Utilisateur analyste) {
        String reference = "INC-" + LocalDateTime.now().format(FORMAT_REFERENCE) + "-" + alerte.getId();
        if (reference.length() > 30) {
            reference = reference.substring(0, 30);
        }
        Incident incident = new Incident(
                reference,
                alerte.getTitre(),
                alerte.getDescription(),
                StatutIncident.OUVERT,
                priorite,
                alerte,
                analyste);
        return incidentRepository.enregistrer(incident);
    }

    private Incident chargerIncident(Long id) {
        return incidentRepository.trouverParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Incident introuvable."));
    }

    private Utilisateur chargerUtilisateur(Long id, String message) {
        return utilisateurRepository.trouverParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException(message));
    }

    private IncidentDto versDto(Incident incident) {
        Utilisateur assigne = incident.getAssigneA();
        return new IncidentDto(
                incident.getId(),
                incident.getReference(),
                incident.getTitre(),
                incident.getDescription(),
                incident.getStatut(),
                incident.getPriorite(),
                incident.getDateCreation(),
                incident.getDateMiseAJour(),
                incident.getDateCloture(),
                incident.getAlerte().getId(),
                assigne != null ? assigne.getId() : null,
                assigne != null ? assigne.getNomUtilisateur() : null
        );
    }

    private CommentaireDto versDto(Commentaire commentaire) {
        return new CommentaireDto(
                commentaire.getId(),
                commentaire.getContenu(),
                commentaire.getDateCreation(),
                commentaire.getAuteur().getId(),
                commentaire.getAuteur().getNomUtilisateur()
        );
    }

    private HistoriqueIncidentDto versDto(HistoriqueIncident historique) {
        return new HistoriqueIncidentDto(
                historique.getId(),
                historique.getAction(),
                historique.getAncienneValeur(),
                historique.getNouvelleValeur(),
                historique.getDateAction(),
                historique.getAuteur().getId(),
                historique.getAuteur().getNomUtilisateur()
        );
    }
}
