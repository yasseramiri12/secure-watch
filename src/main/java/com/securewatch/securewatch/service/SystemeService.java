package com.securewatch.securewatch.service;

import com.securewatch.securewatch.dto.SystemeDto;
import com.securewatch.securewatch.entity.Systeme;
import com.securewatch.securewatch.exception.ConflitException;
import com.securewatch.securewatch.exception.EntiteIntrouvableException;
import com.securewatch.securewatch.repository.SystemeRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
@Transactional
public class SystemeService {

    @Inject
    private SystemeRepository systemeRepository;

    public List<SystemeDto> consulterTous() {
        return systemeRepository.trouverTous().stream()
                .map(this::versDto)
                .toList();
    }

    public SystemeDto consulterParId(Long id) {
        Objects.requireNonNull(id, "L'identifiant du système est obligatoire.");
        return versDto(chargerSysteme(id));
    }

    public SystemeDto creer(String nom, String nomHote, String adresseIP, String typeSysteme, String description) {
        Objects.requireNonNull(nom, "Le nom est obligatoire.");
        Objects.requireNonNull(nomHote, "Le nom d'hôte est obligatoire.");
        Objects.requireNonNull(typeSysteme, "Le type de système est obligatoire.");

        if (systemeRepository.existeParNomHote(nomHote)) {
            throw new ConflitException("Un système avec ce nom d'hôte existe déjà.");
        }

        Systeme systeme = new Systeme(nom, nomHote, adresseIP, typeSysteme, description);
        systemeRepository.enregistrer(systeme);
        return versDto(systeme);
    }

    public SystemeDto modifier(Long id, String nom, String nomHote, String adresseIP,
                               String typeSysteme, String description) {
        Objects.requireNonNull(id, "L'identifiant du système est obligatoire.");
        Objects.requireNonNull(nom, "Le nom est obligatoire.");
        Objects.requireNonNull(nomHote, "Le nom d'hôte est obligatoire.");
        Objects.requireNonNull(typeSysteme, "Le type de système est obligatoire.");

        Systeme systeme = chargerSysteme(id);
        Optional<Systeme> existant = systemeRepository.trouverParNomHote(nomHote);
        if (existant.isPresent() && !existant.get().getId().equals(id)) {
            throw new ConflitException("Un autre système utilise déjà ce nom d'hôte.");
        }

        systeme.modifier(nom, nomHote, adresseIP, typeSysteme, description);
        return versDto(systeme);
    }

    private Systeme chargerSysteme(Long id) {
        return systemeRepository.trouverParId(id)
                .orElseThrow(() -> new EntiteIntrouvableException("Système introuvable."));
    }

    private SystemeDto versDto(Systeme systeme) {
        return new SystemeDto(
                systeme.getId(),
                systeme.getNom(),
                systeme.getNomHote(),
                systeme.getAdresseIP(),
                systeme.getTypeSysteme(),
                systeme.getDescription()
        );
    }
}
