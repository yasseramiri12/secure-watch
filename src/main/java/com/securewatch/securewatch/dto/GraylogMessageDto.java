package com.securewatch.securewatch.dto;

import com.securewatch.securewatch.enumeration.NiveauLog;
import com.securewatch.securewatch.model.Log;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record GraylogMessageDto(
        String idGraylog,
        String index,
        LocalDateTime timestamp,
        String source,
        String message,
        String sourceIp,
        String username,
        String facility,
        Integer syslogLevel,
        NiveauLog severity,
        Map<String, String> additionalFields) {

    public GraylogMessageDto {
        if (idGraylog == null || idGraylog.isBlank()) {
            throw new IllegalArgumentException("L'identifiant Graylog est obligatoire.");
        }
        Objects.requireNonNull(timestamp, "L'horodatage du message Graylog est obligatoire.");
        additionalFields = additionalFields == null
                ? Map.of()
                : Collections.unmodifiableMap(new HashMap<>(additionalFields));
    }

    public Log versLog() {
        Map<String, String> champs = new HashMap<>(additionalFields);
        if (sourceIp != null && !sourceIp.isBlank()) {
            champs.putIfAbsent("source_ip", sourceIp);
        }
        if (username != null && !username.isBlank()) {
            champs.putIfAbsent("username", username);
        }
        if (facility != null && !facility.isBlank()) {
            champs.putIfAbsent("facility", facility);
        }
        if (syslogLevel != null) {
            champs.putIfAbsent("syslog_level", String.valueOf(syslogLevel));
        }
        if (index != null && !index.isBlank()) {
            champs.putIfAbsent("graylog_index", index);
        }
        return new Log(idGraylog, timestamp, source, message, severity, champs);
    }
}
