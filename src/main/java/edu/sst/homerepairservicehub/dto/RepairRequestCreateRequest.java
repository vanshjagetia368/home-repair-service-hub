package edu.sst.homerepairservicehub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record RepairRequestCreateRequest(
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 3000) String description,
        @NotNull Long ownerId,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 80) String> tags,
        @Size(max = 120) String area,
        LocalDate preferredDate,
        @Size(max = 500) String exactAddress,
        @Size(max = 1000) String photoUrl
) {}
