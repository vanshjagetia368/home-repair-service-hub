package edu.sst.homerepairservicehub.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;
import java.util.List;

public record RepairRequestPatchRequest(
        @Size(max = 160) String title,
        @Size(max = 3000) String description,
        @Size(max = 20) List<@NotBlank @Size(max = 80) String> tags,
        @Size(max = 120) String area,
        LocalDate preferredDate,
        @Size(max = 500) String exactAddress
) {}
