package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.CustomerProfileCreateRequest;
import edu.sst.homerepairservicehub.dto.CustomerProfilePatchRequest;
import edu.sst.homerepairservicehub.dto.CustomerProfileReplaceRequest;
import edu.sst.homerepairservicehub.dto.CustomerProfileResponse;
import edu.sst.homerepairservicehub.entity.Account;
import edu.sst.homerepairservicehub.entity.CustomerProfile;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import edu.sst.homerepairservicehub.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class CustomerProfileService {
    private final CustomerProfileRepository repository;
    private final CurrentUser currentUser;

    public CustomerProfileService(CustomerProfileRepository repository, CurrentUser currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    @Transactional
    public CustomerProfileResponse create(CustomerProfileCreateRequest request) {
        Account account = currentUser.account();
        if (!repository.findByAccount_EmailIgnoreCaseOrderByIdAsc(account.getEmail()).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "This account already has a profile");
        }
        ensureEmailAvailable(request.email(), null);
        CustomerProfile profile = new CustomerProfile();
        profile.setName(request.name().trim());
        profile.setEmail(normalizeEmail(request.email()));
        profile.setDescription(request.description().trim());
        profile.setTags(normalizeTags(request.tags()));
        profile.setAccount(account);
        return toResponse(repository.save(profile));
    }

    @Transactional(readOnly = true)
    public List<CustomerProfileResponse> findAll() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponse findById(Long id) {
        return toResponse(getProfile(id));
    }

    @Transactional
    public CustomerProfileResponse replace(Long id, CustomerProfileReplaceRequest request) {
        CustomerProfile profile = getProfile(id);
        currentUser.requireProfileOwner(profile);
        ensureEmailAvailable(request.email(), id);
        profile.setName(request.name().trim());
        profile.setEmail(normalizeEmail(request.email()));
        profile.setDescription(request.description().trim());
        profile.setTags(normalizeTags(request.tags()));
        return toResponse(repository.save(profile));
    }

    @Transactional
    public CustomerProfileResponse patch(Long id, CustomerProfilePatchRequest request) {
        CustomerProfile profile = getProfile(id);
        currentUser.requireProfileOwner(profile);
        if (request.name() != null) {
            requireNonBlank(request.name(), "name");
            profile.setName(request.name().trim());
        }
        if (request.email() != null) {
            requireNonBlank(request.email(), "email");
            ensureEmailAvailable(request.email(), id);
            profile.setEmail(normalizeEmail(request.email()));
        }
        if (request.description() != null) {
            requireNonBlank(request.description(), "description");
            profile.setDescription(request.description().trim());
        }
        if (request.tags() != null) {
            profile.setTags(normalizeTags(request.tags()));
        }
        return toResponse(repository.save(profile));
    }

    @Transactional(readOnly = true)
    public List<CustomerProfileResponse> searchByTag(String tag) {
        requireNonBlank(tag, "tag");
        return repository.findDistinctByTag(tag.trim()).stream().map(this::toResponse).toList();
    }

    private CustomerProfile getProfile(Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profile not found"));
    }

    private void ensureEmailAvailable(String email, Long currentId) {
        repository.findByEmailIgnoreCase(email.trim()).ifPresent(existing -> {
            if (!existing.getId().equals(currentId)) {
                throw new ApiException(HttpStatus.CONFLICT, "A profile already uses this contact email");
            }
        });
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null) return new ArrayList<>();
        return tags.stream().map(String::trim).map(tag -> tag.toLowerCase(Locale.ROOT)).distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    private void requireNonBlank(String value, String field) {
        if (value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, field + " must not be blank");
    }

    private CustomerProfileResponse toResponse(CustomerProfile profile) {
        return new CustomerProfileResponse(profile.getId(), profile.getName(), profile.getEmail(),
                profile.getDescription(), List.copyOf(profile.getTags()));
    }
}
