package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.AuthResponse;
import edu.sst.homerepairservicehub.dto.LoginRequest;
import edu.sst.homerepairservicehub.dto.RegisterRequest;
import edu.sst.homerepairservicehub.entity.Account;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.AccountRepository;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

@Service
public class AuthService {
    private final AccountRepository accountRepository;
    private final CustomerProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long tokenTtlMinutes;

    public AuthService(
            AccountRepository accountRepository,
            CustomerProfileRepository profileRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${app.jwt.ttl-minutes}") long tokenTtlMinutes
    ) {
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.tokenTtlMinutes = tokenTtlMinutes;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (accountRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account already exists for this email");
        }
        Account account = new Account();
        account.setEmail(email);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(request.role());
        accountRepository.save(account);
        return createResponse(account, null);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Account account = accountRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        Long profileId = profileRepository.findByAccount_EmailIgnoreCaseOrderByIdAsc(account.getEmail()).stream()
                .findFirst().map(edu.sst.homerepairservicehub.entity.CustomerProfile::getId)
                .orElse(null);
        return createResponse(account, profileId);
    }

    private AuthResponse createResponse(Account account, Long profileId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("home-repair-service-hub")
                .issuedAt(now)
                .expiresAt(now.plus(tokenTtlMinutes, ChronoUnit.MINUTES))
                .subject(account.getEmail())
                .claim("role", account.getRole().name())
                .claim("accountId", account.getId())
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new AuthResponse(token, "Bearer", account.getId(), profileId, account.getEmail(), account.getRole());
    }
}
