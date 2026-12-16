package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.PrioriteIncident;

public record CreerIncidentRequest(
        Long alerteId,
        PrioriteIncident priorite,
        Long assigneAId) {
}
