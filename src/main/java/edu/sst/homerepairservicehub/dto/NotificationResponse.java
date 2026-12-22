package edu.sst.homerepairservicehub.dto;

import java.time.OffsetDateTime;

public record NotificationResponse(Long id, String message, String eventType, OffsetDateTime createdAt, boolean read) {}
