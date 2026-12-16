package com.securewatch.securewatch.integration;

import com.securewatch.securewatch.dto.GraylogMessageDto;

import java.util.List;

public record GraylogSearchPage(
        List<GraylogMessageDto> messages,
        long totalResults,
        int offset,
        int limit) {

    public GraylogSearchPage {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
