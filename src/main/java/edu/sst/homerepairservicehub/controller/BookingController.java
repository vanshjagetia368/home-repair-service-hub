package edu.sst.homerepairservicehub.controller;

import edu.sst.homerepairservicehub.dto.BookingResponse;
import edu.sst.homerepairservicehub.dto.StatusUpdateRequest;
import edu.sst.homerepairservicehub.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping("/mine")
    public List<BookingResponse> findMine() {
        return service.findMine();
    }

    @GetMapping("/{id}")
    public BookingResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PatchMapping("/{id}/status")
    public BookingResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request) {
        return service.updateStatus(id, request.status());
    }
}
