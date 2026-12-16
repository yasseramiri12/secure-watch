package com.securewatch.securewatch.dto;

import java.util.List;

public record DefinirPermissionsRequest(List<String> permissions) {

    public DefinirPermissionsRequest {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
