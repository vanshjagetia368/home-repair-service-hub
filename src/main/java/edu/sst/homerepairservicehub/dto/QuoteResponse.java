package edu.sst.homerepairservicehub.dto;

import edu.sst.homerepairservicehub.entity.QuoteStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record QuoteResponse(
        Long id,
        Long requestId,
        Long providerId,
        String providerEmail,
        BigDecimal price,
        LocalDate proposedDate,
        String message,
        QuoteStatus status
) {}
