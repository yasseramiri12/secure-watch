package com.securewatch.securewatch.dto;

import java.time.LocalDateTime;

public record ErreurDto(int statut, String message, LocalDateTime horodatage) {
}
