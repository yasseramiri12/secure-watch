package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "SW_ATTRIBUTIONS_PERMISSIONS",
        uniqueConstraints = @UniqueConstraint(
                name = "UK_ATTR_PERM_ROLE_PERM",
                columnNames = {"ROLE_ID", "PERMISSION_ID"}))
public class AttributionPermission implements Serializable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ROLE_ID", nullable = false)
    private Role role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PERMISSION_ID", nullable = false)
    private Permission permission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ACCORDEE_PAR_ID")
    private Utilisateur accordeePar;

    @Column(name = "DATE_ATTRIBUTION", nullable = false, updatable = false)
    private LocalDateTime dateAttribution;

    public AttributionPermission () {}

    public AttributionPermission (Role role, Permission permission, Utilisateur accordeePar) {
        this.role = role;
        this.permission = permission;
        this.accordeePar = accordeePar;
    }

    public Long getId() { return id;}
    public Role getRole() { return role; }
    public Permission getPermission() { return permission; }
    public Utilisateur getAccordeePar() { return accordeePar; }
    public LocalDateTime getDateAttribution() { return dateAttribution; }

    @PrePersist
    protected void avantInsertion() {
        this.dateAttribution = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AttributionPermission autre)) return false;
        return Objects.equals(role, autre.getRole())
                && Objects.equals(permission, autre.getPermission());
    }

    @Override
    public int hashCode() {
        return Objects.hash(role, permission);
    }
}
