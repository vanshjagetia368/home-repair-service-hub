package edu.sst.homerepairservicehub.dto;

import edu.sst.homerepairservicehub.entity.BookingStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BookingResponse(
        Long id,
        Long requestId,
        Long quoteId,
        Long customerId,
        Long providerId,
        BigDecimal agreedPrice,
        LocalDate agreedDate,
        BookingStatus status,
        String exactAddress
) {}
