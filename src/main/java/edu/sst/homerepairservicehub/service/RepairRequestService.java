package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.RepairRequestCreateRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestPatchRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestReplaceRequest;
import edu.sst.homerepairservicehub.dto.RepairRequestResponse;
import edu.sst.homerepairservicehub.entity.*;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.BookingRepository;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import edu.sst.homerepairservicehub.repository.QuoteRepository;
import edu.sst.homerepairservicehub.repository.RepairRequestRepository;
import edu.sst.homerepairservicehub.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class RepairRequestService {
    private final RepairRequestRepository repository;
    private final CustomerProfileRepository profileRepository;
    private final BookingRepository bookingRepository;
    private final QuoteRepository quoteRepository;
    private final CurrentUser currentUser;

    public RepairRequestService(
            RepairRequestRepository repository,
            CustomerProfileRepository profileRepository,
            BookingRepository bookingRepository,
            QuoteRepository quoteRepository,
            CurrentUser currentUser
    ) {
        this.repository = repository;
        this.profileRepository = profileRepository;
        this.bookingRepository = bookingRepository;
        this.quoteRepository = quoteRepository;
        this.currentUser = currentUser;
    }

    @Transactional
    public RepairRequestResponse create(RepairRequestCreateRequest request) {
        currentUser.requireRole(Role.CUSTOMER);
        CustomerProfile owner = profileRepository.findById(request.ownerId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Owner profile not found"));
        currentUser.requireProfileOwner(owner);
        RepairRequest repairRequest = new RepairRequest();
        repairRequest.setTitle(request.title().trim());
        repairRequest.setDescription(request.description().trim());
        repairRequest.setOwner(owner);
        repairRequest.setTags(normalizeTags(request.tags()));
        repairRequest.setArea(clean(request.area()));
        repairRequest.setPreferredDate(request.preferredDate());
        repairRequest.setExactAddress(clean(request.exactAddress()));
        repairRequest.setPhotoUrl(clean(request.photoUrl()));
        repairRequest.setStatus(RequestStatus.OPEN);
        return toResponse(repository.save(repairRequest));
    }

    @Transactional(readOnly = true)
    public List<RepairRequestResponse> findAll() {
        if (currentUser.account().getRole() == Role.PROVIDER) {
            return repository.findByStatus(RequestStatus.OPEN).stream().map(this::toResponse).toList();
        }
        return repository.findByOwner_Id(currentUser.profile().getId()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public RepairRequestResponse findById(Long id) {
        RepairRequest request = getRequest(id);
        requireReadAccess(request);
        return toResponse(request);
    }

    @Transactional
    public RepairRequestResponse replace(Long id, RepairRequestReplaceRequest request) {
        RepairRequest existing = getRequestForUpdate(id);
        requireOwner(existing);
        if (existing.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only open requests can be changed");
        }
        if (!existing.getOwner().getId().equals(request.ownerId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The owner cannot be changed");
        }
        existing.setTitle(request.title().trim());
        existing.setDescription(request.description().trim());
        existing.setTags(normalizeTags(request.tags()));
        existing.setArea(clean(request.area()));
        existing.setPreferredDate(request.preferredDate());
        existing.setExactAddress(clean(request.exactAddress()));
        return toResponse(repository.save(existing));
    }

    @Transactional
    public RepairRequestResponse patch(Long id, RepairRequestPatchRequest request) {
        RepairRequest existing = getRequestForUpdate(id);
        requireOwner(existing);
        if (existing.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only open requests can be changed");
        }
        if (request.title() != null) {
            requireNonBlank(request.title(), "title");
            existing.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            requireNonBlank(request.description(), "description");
            existing.setDescription(request.description().trim());
        }
        if (request.tags() != null) existing.setTags(normalizeTags(request.tags()));
        if (request.area() != null) existing.setArea(clean(request.area()));
        if (request.preferredDate() != null) existing.setPreferredDate(request.preferredDate());
        if (request.exactAddress() != null) existing.setExactAddress(clean(request.exactAddress()));
        return toResponse(repository.save(existing));
    }

    @Transactional(readOnly = true)
    public List<RepairRequestResponse> searchByTag(String tag) {
        requireNonBlank(tag, "tag");
        return filterVisible(repository.findDistinctByTag(tag.trim()));
    }

    @Transactional(readOnly = true)
    public List<RepairRequestResponse> findByOwnerId(Long ownerId) {
        if (!profileRepository.existsById(ownerId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Owner profile not found");
        }
        return filterVisible(repository.findByOwner_Id(ownerId));
    }

    @Transactional(readOnly = true)
    public List<RepairRequestResponse> searchOpen(String category, String area) {
        currentUser.requireRole(Role.PROVIDER);
        List<RepairRequest> matches;
        if (category != null && !category.isBlank()) {
            matches = repository.findOpenByCategory(RequestStatus.OPEN, category.trim());
        } else if (area != null && !area.isBlank()) {
            matches = repository.findByStatusAndAreaIgnoreCase(RequestStatus.OPEN, area.trim());
        } else {
            matches = repository.findByStatus(RequestStatus.OPEN);
        }
        if (area != null && !area.isBlank() && category != null && !category.isBlank()) {
            matches = matches.stream().filter(item -> item.getArea() != null && item.getArea().equalsIgnoreCase(area.trim())).toList();
        }
        return matches.stream().map(this::toResponse).toList();
    }

    @Transactional
    public RepairRequestResponse setPhotoUrl(Long id, String photoUrl) {
        RepairRequest request = getRequestForUpdate(id);
        requireOwner(request);
        if (request.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only open requests can be changed");
        }
        request.setPhotoUrl(photoUrl);
        return toResponse(repository.save(request));
    }

    @Transactional
    public RepairRequestResponse cancel(Long id) {
        RepairRequest request = getRequestForUpdate(id);
        requireOwner(request);
        if (request.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only open requests can be cancelled");
        }
        request.setStatus(RequestStatus.CANCELLED);
        quoteRepository.findByRequest_IdAndStatus(id, QuoteStatus.ACTIVE)
                .forEach(quote -> quote.setStatus(QuoteStatus.CLOSED));
        return toResponse(repository.save(request));
    }

    @Transactional(readOnly = true)
    public void validatePhotoUpload(Long id) {
        RepairRequest request = getRequest(id);
        requireOwner(request);
        if (request.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only open requests can be changed");
        }
    }

    private List<RepairRequestResponse> filterVisible(List<RepairRequest> requests) {
        if (currentUser.account().getRole() == Role.CUSTOMER) {
            Long profileId = currentUser.profile().getId();
            return requests.stream().filter(item -> item.getOwner().getId().equals(profileId)).map(this::toResponse).toList();
        }
        return requests.stream().filter(item -> item.getStatus() == RequestStatus.OPEN).map(this::toResponse).toList();
    }

    private void requireReadAccess(RepairRequest request) {
        if (currentUser.account().getRole() == Role.CUSTOMER) {
            requireOwner(request);
        } else if (request.getStatus() != RequestStatus.OPEN) {
            boolean bookedProvider = bookingRepository.findByRequest_Id(request.getId())
                    .map(booking -> booking.getProvider().getEmail().equalsIgnoreCase(currentUser.email()))
                    .orElse(false);
            if (!bookedProvider) throw new ApiException(HttpStatus.FORBIDDEN, "This request is not available to you");
        }
    }

    private void requireOwner(RepairRequest request) {
        if (currentUser.account().getRole() != Role.CUSTOMER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You do not own this repair request");
        }
        currentUser.requireProfileOwner(request.getOwner());
    }

    private RepairRequest getRequest(Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
    }

    private RepairRequest getRequestForUpdate(Long id) {
        return repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null) return new ArrayList<>();
        return tags.stream().map(String::trim).map(tag -> tag.toLowerCase(Locale.ROOT)).distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void requireNonBlank(String value, String field) {
        if (value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, field + " must not be blank");
    }

    private RepairRequestResponse toResponse(RepairRequest request) {
        String address = null;
        boolean owner = request.getOwner().getAccount() != null
                && request.getOwner().getAccount().getEmail().equalsIgnoreCase(currentUser.email());
        boolean winningProvider = bookingRepository.findByRequest_Id(request.getId())
                .map(booking -> booking.getProvider().getEmail().equalsIgnoreCase(currentUser.email()))
                .orElse(false);
        if (owner || winningProvider) address = request.getExactAddress();
        return new RepairRequestResponse(request.getId(), request.getTitle(), request.getDescription(),
                List.copyOf(request.getTags()), request.getOwner().getId(), request.getOwner().getName(),
                request.getArea(), request.getPreferredDate(), address, request.getPhotoUrl(), request.getStatus());
    }
}
