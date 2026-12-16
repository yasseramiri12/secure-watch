package com.securewatch.securewatch.dto;

public record ResultatAnalyseDto(
        int logsAnalyses,
        int reglesDeclenchees,
        int alertesGenerees,
        int incidentsCrees) {
}
