package edu.sst.homerepairservicehub.dto;

import edu.sst.homerepairservicehub.entity.Role;

public record AuthResponse(String token, String tokenType, Long accountId, Long profileId, String email, Role role) {}
