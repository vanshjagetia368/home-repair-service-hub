package edu.sst.homerepairservicehub.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CustomerProfilePatchRequest(
        @Size(max = 120) String name,
        @Email @Size(max = 254) String email,
        @Size(max = 500) String description,
        @Size(max = 20) List<@NotBlank @Size(max = 80) String> tags
) {}
