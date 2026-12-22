package edu.sst.homerepairservicehub.service;

import edu.sst.homerepairservicehub.dto.BookingResponse;
import edu.sst.homerepairservicehub.dto.QuoteCreateRequest;
import edu.sst.homerepairservicehub.dto.QuoteResponse;
import edu.sst.homerepairservicehub.entity.*;
import edu.sst.homerepairservicehub.exception.ApiException;
import edu.sst.homerepairservicehub.repository.BookingRepository;
import edu.sst.homerepairservicehub.repository.QuoteRepository;
import edu.sst.homerepairservicehub.repository.RepairRequestRepository;
import edu.sst.homerepairservicehub.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class QuoteService {
    private final QuoteRepository quoteRepository;
    private final RepairRequestRepository requestRepository;
    private final BookingRepository bookingRepository;
    private final CurrentUser currentUser;
    private final NotificationService notificationService;

    public QuoteService(
            QuoteRepository quoteRepository,
            RepairRequestRepository requestRepository,
            BookingRepository bookingRepository,
            CurrentUser currentUser,
            NotificationService notificationService
    ) {
        this.quoteRepository = quoteRepository;
        this.requestRepository = requestRepository;
        this.bookingRepository = bookingRepository;
        this.currentUser = currentUser;
        this.notificationService = notificationService;
    }

    @Transactional
    public QuoteResponse create(Long requestId, QuoteCreateRequest request) {
        currentUser.requireRole(Role.PROVIDER);
        RepairRequest repairRequest = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
        if (repairRequest.getStatus() != RequestStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Quotes can only be submitted to open requests");
        }
        if (request.proposedDate().isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The proposed date cannot be in the past");
        }
        Account provider = currentUser.account();
        if (quoteRepository.existsByRequest_IdAndProvider_IdAndStatus(requestId, provider.getId(), QuoteStatus.ACTIVE)) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have an active quote for this request");
        }
        Quote quote = new Quote();
        quote.setRequest(repairRequest);
        quote.setProvider(provider);
        quote.setPrice(request.price());
        quote.setProposedDate(request.proposedDate());
        quote.setMessage(request.message());
        quote.setStatus(QuoteStatus.ACTIVE);
        return toResponse(quoteRepository.save(quote));
    }

    @Transactional(readOnly = true)
    public List<QuoteResponse> findForRequest(Long requestId) {
        RepairRequest repairRequest = requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
        if (currentUser.account().getRole() == Role.CUSTOMER) {
            if (repairRequest.getOwner().getAccount() == null
                    || !repairRequest.getOwner().getAccount().getEmail().equalsIgnoreCase(currentUser.email())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You cannot view quotes for this request");
            }
            return quoteRepository.findByRequest_IdOrderByIdAsc(requestId).stream().map(this::toResponse).toList();
        }
        return quoteRepository.findByRequest_IdOrderByIdAsc(requestId).stream()
                .filter(quote -> quote.getProvider().getEmail().equalsIgnoreCase(currentUser.email()))
                .map(this::toResponse).toList();
    }

    @Transactional
    public QuoteResponse withdraw(Long quoteId) {
        currentUser.requireRole(Role.PROVIDER);
        Long requestId = quoteRepository.findRequestIdByQuoteId(quoteId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quote not found"));
        RepairRequest repairRequest = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
        Quote quote = quoteRepository.findByIdAndProvider_EmailIgnoreCase(quoteId, currentUser.email())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quote not found"));
        if (repairRequest.getStatus() != RequestStatus.OPEN || quote.getStatus() != QuoteStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Only active quotes on open requests can be withdrawn");
        }
        quote.setStatus(QuoteStatus.WITHDRAWN);
        return toResponse(quoteRepository.save(quote));
    }

    @Transactional
    public BookingResponse accept(Long quoteId) {
        currentUser.requireRole(Role.CUSTOMER);
        Long requestId = quoteRepository.findRequestIdByQuoteId(quoteId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quote not found"));
        RepairRequest repairRequest = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Repair request not found"));
        if (repairRequest.getOwner().getAccount() == null
                || !repairRequest.getOwner().getAccount().getEmail().equalsIgnoreCase(currentUser.email())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot accept a quote for this request");
        }
        Quote quote = quoteRepository.findById(quoteId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quote not found"));
        if (repairRequest.getStatus() != RequestStatus.OPEN
                || quote.getStatus() != QuoteStatus.ACTIVE
                || !quote.getRequest().getId().equals(repairRequest.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "This request or quote is no longer available");
        }
        if (bookingRepository.findByRequest_Id(repairRequest.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A booking already exists for this request");
        }
        quote.setStatus(QuoteStatus.ACCEPTED);
        quoteRepository.save(quote);
        quoteRepository.findByRequest_IdAndStatus(repairRequest.getId(), QuoteStatus.ACTIVE)
                .stream().filter(other -> !other.getId().equals(quote.getId()))
                .forEach(other -> other.setStatus(QuoteStatus.CLOSED));
        repairRequest.setStatus(RequestStatus.BOOKED);

        Booking booking = new Booking();
        booking.setRequest(repairRequest);
        booking.setQuote(quote);
        booking.setProvider(quote.getProvider());
        booking.setAgreedPrice(quote.getPrice());
        booking.setAgreedDate(quote.getProposedDate());
        booking.setStatus(BookingStatus.SCHEDULED);
        bookingRepository.save(booking);
        notificationService.notify(quote.getProvider(), "QUOTE_ACCEPTED",
                "Your quote for repair request " + repairRequest.getId() + " was accepted.");
        return toBookingResponse(booking);
    }

    private QuoteResponse toResponse(Quote quote) {
        return new QuoteResponse(quote.getId(), quote.getRequest().getId(), quote.getProvider().getId(),
                quote.getProvider().getEmail(), quote.getPrice(), quote.getProposedDate(), quote.getMessage(), quote.getStatus());
    }

    private BookingResponse toBookingResponse(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getRequest().getId(), booking.getQuote().getId(),
                booking.getRequest().getOwner().getId(), booking.getProvider().getId(), booking.getAgreedPrice(),
                booking.getAgreedDate(), booking.getStatus(), booking.getRequest().getExactAddress());
    }
}
