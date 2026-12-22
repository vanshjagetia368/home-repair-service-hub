package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.BookingResponse;
import edu.sst.homerepairservicehub.entity.*;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.BookingRepository;
import edu.sst.homerepairservicehub.repository.CustomerProfileRepository;
import edu.sst.homerepairservicehub.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BookingService {
    private final BookingRepository repository;
    private final CustomerProfileRepository profileRepository;
    private final CurrentUser currentUser;
    private final NotificationService notificationService;

    public BookingService(
            BookingRepository repository,
            CustomerProfileRepository profileRepository,
            CurrentUser currentUser,
            NotificationService notificationService
    ) {
        this.repository = repository;
        this.profileRepository = profileRepository;
        this.currentUser = currentUser;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public BookingResponse findById(Long id) {
        Booking booking = getBooking(id);
        requireParticipant(booking);
        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> findMine() {
        if (currentUser.account().getRole() == Role.CUSTOMER) {
            CustomerProfile profile = profileRepository.findByAccount_EmailIgnoreCaseOrderByIdAsc(currentUser.email())
                    .stream().findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profile not found"));
            return repository.findByRequest_Owner_IdOrderByIdDesc(profile.getId()).stream().map(this::toResponse).toList();
        }
        return repository.findByProvider_EmailIgnoreCaseOrderByIdDesc(currentUser.email()).stream().map(this::toResponse).toList();
    }

    @Transactional
    public BookingResponse updateStatus(Long id, BookingStatus nextStatus) {
        currentUser.requireRole(Role.PROVIDER);
        Booking booking = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.getProvider().getEmail().equalsIgnoreCase(currentUser.email())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the booked provider can update this booking");
        }
        boolean validTransition = (booking.getStatus() == BookingStatus.SCHEDULED && nextStatus == BookingStatus.IN_PROGRESS)
                || (booking.getStatus() == BookingStatus.IN_PROGRESS && nextStatus == BookingStatus.COMPLETED);
        if (!validTransition) {
            throw new ApiException(HttpStatus.CONFLICT, "Booking status must move from Scheduled to In Progress to Completed");
        }
        booking.setStatus(nextStatus);
        Booking saved = repository.save(booking);
        Account customer = booking.getRequest().getOwner().getAccount();
        if (customer != null) {
            notificationService.notify(customer, "BOOKING_STATUS_CHANGED",
                    "Booking " + booking.getId() + " status changed to " + nextStatus + ".");
        }
        return toResponse(saved);
    }

    private Booking getBooking(Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private void requireParticipant(Booking booking) {
        boolean provider = booking.getProvider().getEmail().equalsIgnoreCase(currentUser.email());
        boolean customer = booking.getRequest().getOwner().getAccount() != null
                && booking.getRequest().getOwner().getAccount().getEmail().equalsIgnoreCase(currentUser.email());
        if (!provider && !customer) throw new ApiException(HttpStatus.FORBIDDEN, "You cannot access this booking");
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getRequest().getId(), booking.getQuote().getId(),
                booking.getRequest().getOwner().getId(), booking.getProvider().getId(), booking.getAgreedPrice(),
                booking.getAgreedDate(), booking.getStatus(), booking.getRequest().getExactAddress());
    }
}
