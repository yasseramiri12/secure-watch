package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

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

    @OneToMany(mappedBy = "role", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private Set<AttributionPermission> attributionPermissions = new HashSet<>();         //L'attribut est private car il y a une méthode ajouterPermission (meme chose pour delete)

    @OneToMany(mappedBy = "role", fetch = FetchType.LAZY)
    private Set<AttributionRole> attributionRoles = new HashSet<>();

    @Version
    @Column(name = "VERSION")
    private int version;

    protected Role() {}

    public Role (String code, String libelle, String description, boolean roleSysteme) {
        this.code = Objects.requireNonNull(code, "Le code est obligatoire");
        this.libelle = Objects.requireNonNull(libelle, "Le libellé est obligatoire");
        this.description = description;
        this.roleSysteme = roleSysteme;
    }

    @PrePersist
    protected void avantInsertion(){
        this.dateCreation = LocalDateTime.now();
    }

    @PreUpdate
    protected void avantModification(){
        this.dateModification = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public boolean isRoleSysteme() { return roleSysteme; }
    public LocalDateTime getDateCreation() { return dateCreation; }
    public LocalDateTime getDateModification() { return dateModification; }
    public Set<AttributionPermission> getAttributionPermissions() {
        return Collections.unmodifiableSet(attributionPermissions);
    }
    public Set<AttributionRole> getAttributionRoles() {
        return Collections.unmodifiableSet(attributionRoles);
    }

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

    public boolean ajouterPermission(Permission permission, Utilisateur auteur) {
        Objects.requireNonNull(permission, "La permission est obligatoire");
        return attributionPermissions.add(new AttributionPermission(this, permission, auteur));
    }

    public boolean retirerPermission(Permission permission) {
        Objects.requireNonNull(permission, "La permission est obligatoire");

        boolean retiree = false;
        Iterator<AttributionPermission> iterator = attributionPermissions.iterator();

        while (iterator.hasNext()) {
            AttributionPermission attribution = iterator.next();

            if (attribution.getPermission().equals(permission)) {
                iterator.remove();
                retiree = true;
            }
        }
        return retiree;
    }
}
