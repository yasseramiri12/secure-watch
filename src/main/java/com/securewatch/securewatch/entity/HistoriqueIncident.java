package com.securewatch.securewatch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "SW_HISTORIQUES_INCIDENTS")
public class HistoriqueIncident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "ACTION", nullable = false, length = 50)
    private String action;

    @Column(name = "ANCIENNE_VALEUR", length = 255)
    private String ancienneValeur;

    @Column(name = "NOUVELLE_VALEUR", length = 255)
    private String nouvelleValeur;

    @Column(name = "DATE_ACTION", nullable = false, updatable = false)
    private LocalDateTime dateAction;

    protected HistoriqueIncident() {}

    public Long getId() {
        return id;
    }

    public String getAction() {
        return action;
    }

    public String getAncienneValeur() {
        return ancienneValeur;
    }

    public String getNouvelleValeur() {
        return nouvelleValeur;
    }

    public LocalDateTime getDateAction() {
        return dateAction;
    }
}

