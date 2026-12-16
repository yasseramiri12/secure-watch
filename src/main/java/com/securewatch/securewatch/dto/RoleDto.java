package com.securewatch.securewatch.dto;

import java.util.List;

public record RoleDto(
        Long id,
        String code,
        String libelle,
        String description,
        boolean roleSysteme,
        List<String> permissions) {

    public RoleDto {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
