package com.securewatch.securewatch.entity;

import com.securewatch.securewatch.enumeration.SeveriteAlerte;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "SW_ALERTES")
public class Alerte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "TITRE", nullable = false, length = 150)
    private String titre;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "SEVERITE", nullable = false, length = 20)
    private SeveriteAlerte severite;

    @Column(name = "DATE_GENERATION", nullable = false, updatable = false)
    private LocalDateTime dateGeneration;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "SW_ALERTES_LOGS_GRAYLOG", joinColumns = @JoinColumn(name = "ALERTE_ID"))
    @Column(name = "ID_LOG_GRAYLOG", nullable = false, length = 100)
    private List<String> identifiantsLogsGraylog = new ArrayList<>();

    protected Alerte() {}

    public Long getId() {
        return id;
    }

    public String getTitre() {
        return titre;
    }

    public String getDescription() {
        return description;
    }

    public SeveriteAlerte getSeverite() {
        return severite;
    }

    public LocalDateTime getDateGeneration() {
        return dateGeneration;
    }

    public List<String> getIdentifiantsLogsGraylog() {
        return identifiantsLogsGraylog;
    }
}

