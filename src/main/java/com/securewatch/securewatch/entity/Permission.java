package com.securewatch.securewatch.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "SW_PERMISSIONS")

public class Permission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID")
    private Long id;
    @Column(name = "CODE", nullable = false, length = 60, unique = true, updatable = false)
    private String code;
    @Column(name = "DESCRIPTION")
    private String description;
    @Column(name = "CATEGORIE", nullable = false, length = 50)
    private String categorie;
    @Column(name = "DATE_CREATION", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    protected Permission() {}

    public Permission(String code, String description, String categorie){
        this.code = Objects.requireNonNull(code, "Le code est obligatoire");
        this.description = description;
        this.categorie = Objects.requireNonNull(categorie, "La catégorie est obligatoire");
    }

    @PrePersist
    protected void avantInsertion(){
        this.dateCreation = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getDescription() { return description; }
    public String getCategorie() { return categorie; }
    public LocalDateTime getDateCreation() { return dateCreation; }

    public void setCategorie(String categorie) { this.categorie = categorie; }
    public void setDescription(String description) { this.description = description; }

    @Override
    public boolean equals(Object o){
        if (this == o) return true;
        if (!(o instanceof Permission autre)) return false;
        return Objects.equals(code, autre.getCode());
    }

    @Override
    public int hashCode(){
        return Objects.hashCode(code);
    }
}
