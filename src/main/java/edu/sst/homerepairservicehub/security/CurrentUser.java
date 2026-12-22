package edu.sst.homerepairservicehub.security;

import edu.sst.homerepairservicehub.entity.Account;
import edu.sst.homerepairservicehub.entity.CustomerProfile;
import edu.sst.homerepairservicehub.entity.Role;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.AccountRepository;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {
    private final AccountRepository accountRepository;
    private final CustomerProfileRepository profileRepository;

    public CurrentUser(AccountRepository accountRepository, CustomerProfileRepository profileRepository) {
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
    }

    public String email() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null || "anonymousUser".equals(authentication.getName())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        return authentication.getName();
    }

    public Account account() {
        return accountRepository.findByEmailIgnoreCase(email())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Account not found"));
    }

    public void requireRole(Role role) {
        if (account().getRole() != role) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires the " + role + " role");
        }
    }

    public CustomerProfile profile() {
        return profileRepository.findByAccount_EmailIgnoreCaseOrderByIdAsc(email()).stream().findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Create a profile before using this feature"));
    }

    public void requireProfileOwner(CustomerProfile profile) {
        if (profile.getAccount() == null || !profile.getAccount().getEmail().equalsIgnoreCase(email())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this profile");
        }
    }
}
