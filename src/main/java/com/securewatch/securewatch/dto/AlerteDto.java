package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.SeveriteAlerte;

import java.time.LocalDateTime;
import java.util.List;

public record AlerteDto(
        Long id,
        String titre,
        String description,
        SeveriteAlerte severite,
        LocalDateTime dateGeneration,
        Long systemeId,
        String systemeNom,
        Long regleId,
        String regleNom,
        int nombreEvenements,
        List<String> identifiantsLogsGraylog,
        Long incidentId) {

    public AlerteDto {
        identifiantsLogsGraylog = identifiantsLogsGraylog == null
                ? List.of()
                : List.copyOf(identifiantsLogsGraylog);
    }
}
