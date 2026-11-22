package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "SW_ATTRIBUTIONS_ROLES",
        uniqueConstraints = @UniqueConstraint(
                name = "UK_ATTR_ROLE_UTIL_ROLE",
                columnNames = {"UTILISATEUR_ID", "ROLE_ID"}))
public class AttributionRole {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ROLE_ID", nullable = false)
    private Role role;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "UTILISATEUR_ID", nullable = false)
    private Utilisateur utilisateur;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ATTRIBUEE_PAR_ID")
    private Utilisateur attribuePar;

    @Column(name = "DATE_ATTRIBUTION", nullable = false, updatable = false)
    private LocalDateTime dateAttribution;

    protected AttributionRole() {}

    public AttributionRole(Role role, Utilisateur utilisateur, Utilisateur attribuePar) {
        this.role = Objects.requireNonNull(role, "Le rôle est obligatoire");
        this.utilisateur = Objects.requireNonNull(utilisateur, "L'utilisateur est obligatoire");
        this.attribuePar = attribuePar;
    }

    public Long getId() { return id; }
    public Role getRole() { return role; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public Utilisateur getAttribuePar() { return attribuePar; }
    public LocalDateTime getDateAttribution() { return dateAttribution; }

    @PrePersist
    protected void avantInsertion() {
        this.dateAttribution = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AttributionRole autre)) return false;
        return Objects.equals(role, autre.getRole())
                && Objects.equals(utilisateur, autre.getUtilisateur());
    }

    @Override
    public int hashCode() {
        return Objects.hash(role, utilisateur);
    }

}
