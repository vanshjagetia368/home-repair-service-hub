package edu.sst.homerepairservicehub.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record QuoteCreateRequest(
        @NotNull @DecimalMin(value = "0.01") BigDecimal price,
        @NotNull LocalDate proposedDate,
        @Size(max = 1200) String message
) {}
