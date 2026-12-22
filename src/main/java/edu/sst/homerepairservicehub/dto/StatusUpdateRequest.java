package edu.sst.homerepairservicehub.dto;

import edu.sst.homerepairservicehub.entity.BookingStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(@NotNull BookingStatus status) {}
