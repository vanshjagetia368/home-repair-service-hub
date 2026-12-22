package edu.sst.homerepairservicehub.controller;

import edu.sst.homerepairservicehub.dto.BookingResponse;
import edu.sst.homerepairservicehub.dto.QuoteCreateRequest;
import edu.sst.homerepairservicehub.dto.QuoteResponse;
import edu.sst.homerepairservicehub.service.QuoteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class QuoteController {
    private final QuoteService service;

    public QuoteController(QuoteService service) {
        this.service = service;
    }

    @PostMapping("/api/listings/{requestId}/quotes")
    @ResponseStatus(HttpStatus.CREATED)
    public QuoteResponse create(@PathVariable Long requestId, @Valid @RequestBody QuoteCreateRequest request) {
        return service.create(requestId, request);
    }

    @GetMapping("/api/listings/{requestId}/quotes")
    public List<QuoteResponse> findForRequest(@PathVariable Long requestId) {
        return service.findForRequest(requestId);
    }

    @PostMapping("/api/quotes/{quoteId}/withdraw")
    public QuoteResponse withdraw(@PathVariable Long quoteId) {
        return service.withdraw(quoteId);
    }

    @PostMapping("/api/quotes/{quoteId}/accept")
    public BookingResponse accept(@PathVariable Long quoteId) {
        return service.accept(quoteId);
    }
}
