package edu.sst.homerepairservicehub.dto;

import edu.sst.homerepairservicehub.entity.RequestStatus;

import java.time.LocalDate;
import java.util.List;

public record RepairRequestResponse(
        Long id,
        String title,
        String description,
        List<String> tags,
        Long ownerId,
        String ownerName,
        String area,
        LocalDate preferredDate,
        String exactAddress,
        String photoUrl,
        RequestStatus status
) {}
