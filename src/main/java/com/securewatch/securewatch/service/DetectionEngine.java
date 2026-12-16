package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.RegleDetectionDto;
import com.securewatch.securewatch.entity.RegleDetection;
import com.securewatch.securewatch.entity.Utilisateur;
import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.model.Log;
import com.securewatch.securewatch.repository.AlerteRepository;
import com.securewatch.securewatch.repository.RegleDetectionRepository;
import com.securewatch.securewatch.repository.UtilisateurRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ApplicationScoped
@Transactional
public class DetectionEngine {

    @Inject
    private RegleDetectionRepository regleDetectionRepository;

    @Inject
    private AlerteRepository alerteRepository;

    @Inject
    private UtilisateurRepository utilisateurRepository;

    public DetectionEngine() {
    }

    public DetectionEngine(RegleDetectionRepository regleDetectionRepository,
                           AlerteRepository alerteRepository,
                           UtilisateurRepository utilisateurRepository) {
        this.regleDetectionRepository = regleDetectionRepository;
        this.alerteRepository = alerteRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    public Map<RegleDetection, List<Log>> detecter(List<Log> logs) {
        if (logs == null || logs.isEmpty()) {
            return Map.of();
        }
        Map<RegleDetection, List<Log>> declenchements = new LinkedHashMap<>();
        for (RegleDetection regle : regleDetectionRepository.trouverActives()) {
            List<Log> correspondants = regle.evaluer(logs);
            if (!correspondants.isEmpty()) {
                declenchements.put(regle, correspondants);
            }
        }
        return declenchements;
    }

    public List<RegleDetectionDto> consulterRegles() {
        return regleDetectionRepository.trouverTous().stream()
                .map(this::versDto)
                .toList();
    }

    public RegleDetectionDto consulterRegle(Long id) {
        Objects.requireNonNull(id, "L'identifiant de la règle est obligatoire.");
        return versDto(chargerRegle(id));
    }

    public RegleDetectionDto creerRegle(String nom, String description, String critere, int seuil,
                                        int fenetreSecondes, NiveauLog niveauMinimal,
                                        SeveriteAlerte severiteAlerte, boolean active, Long createurId) {
        Objects.requireNonNull(createurId, "L'identifiant du créateur est obligatoire.");
        Utilisateur createur = utilisateurRepository.trouverParId(createurId)
                .orElseThrow(() -> new EntiteIntrouvableException("Utilisateur créateur introuvable."));

        RegleDetection regle = new RegleDetection(
                nom, description, critere, seuil, fenetreSecondes,
                niveauMinimal, severiteAlerte, active, createur);
        regleDetectionRepository.enregistrer(regle);
        return versDto(regle);
    }

    public RegleDetectionDto modifierRegle(Long id, String nom, String description, String critere,
                                           int seuil, int fenetreSecondes, NiveauLog niveauMinimal,
                                           SeveriteAlerte severiteAlerte) {
        Objects.requireNonNull(id, "L'identifiant de la règle est obligatoire.");
        RegleDetection regle = chargerRegle(id);
        regle.modifier(nom, description, critere, seuil, fenetreSecondes, niveauMinimal, severiteAlerte);
        return versDto(regle);
    }

    public void activerRegle(Long id) {
        Objects.requireNonNull(id, "L'identifiant de la règle est obligatoire.");
        chargerRegle(id).activer();
    }

    public void desactiverRegle(Long id) {
        Objects.requireNonNull(id, "L'identifiant de la règle est obligatoire.");
        chargerRegle(id).desactiver();
    }

    public void supprimerRegle(Long id) {
        Objects.requireNonNull(id, "L'identifiant de la règle est obligatoire.");
        RegleDetection regle = chargerRegle(id);
        if (alerteRepository.compterParRegle(id) > 0) {
            throw new ConflitException("Impossible de supprimer une règle liée à des alertes.");
        }
        regleDetectionRepository.supprimer(regle);
    }

    private RegleDetection chargerRegle(Long id) {
        return regleDetectionRepository.trouverParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Rôle ou règle introuvable."));
    }

    private RegleDetectionDto versDto(RegleDetection regle) {
        return new RegleDetectionDto(
                regle.getId(),
                regle.getNom(),
                regle.getDescription(),
                regle.getCritere(),
                regle.getSeuil(),
                regle.getFenetreSecondes(),
                regle.getNiveauMinimal(),
                regle.getSeveriteAlerte(),
                regle.isActive(),
                regle.getDateCreation(),
                regle.getDateModification(),
                regle.getCreePar().getNomUtilisateur()
        );
    }
}
