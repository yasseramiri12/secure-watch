package com.securewatch.securewatch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "SW_SYSTEMES")
public class Systeme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "NOM", nullable = false, length = 100)
    private String nom;

    @Column(name = "NOM_HOTE", nullable = false, length = 255)
    private String nomHote;

    @Column(name = "ADRESSE_IP", length = 45)
    private String adresseIP;

    @Column(name = "TYPE_SYSTEME", nullable = false, length = 50)
    private String typeSysteme;

    @Column(name = "DESCRIPTION", length = 255)
    private String description;

    protected Systeme() {}

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getNomHote() {
        return nomHote;
    }

    public String getAdresseIP() {
        return adresseIP;
    }

    public String getTypeSysteme() {
        return typeSysteme;
    }

    public String getDescription() {
        return description;
    }
}

