package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "SW_ROLES")
public class Role {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @Column(name = "CODE",length = 60, nullable = false, unique = true, updatable = false)
    private String code;

    @Column(name = "LIBELLE", nullable = false)
    private String libelle;

    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "ROLE_SYSTEME", nullable = false)
    private boolean roleSysteme;

    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(name = "DATE_MODIFICATION")
    private LocalDateTime dateModification;

    @OneToMany(mappedBy = "role", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AttributionPermission> attributionsPermissions = new ArrayList<>();

    @Version
    private int version;

    public Role() {}

    public Role (String code, String libelle, String description, boolean roleSysteme) {
        this.code = code;
        this.libelle = libelle;
        this.description = description;
        this.roleSysteme = roleSysteme;
    }

    @PrePersist
    public void avantInsertion(){
        this.dateCreation = LocalDateTime.now();
    }

    @PreUpdate
    public void avantModification(){
        this.dateModification = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public boolean isRoleSysteme() { return roleSysteme; }
    public LocalDateTime getDateCreation() { return dateCreation; }
    public LocalDateTime getDateModification() { return dateModification; }

    public void setLibelle (String libelle) { this.libelle = libelle; }
    public void setDescription (String description) { this.description = description; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Role autre)) return false;
        return Objects.equals(code, autre.getCode());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }
}
