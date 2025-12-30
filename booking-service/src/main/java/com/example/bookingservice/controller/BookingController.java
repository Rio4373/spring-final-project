package com.example.bookingservice.controller;

import com.example.bookingservice.dto.BookingRequest;
import com.example.bookingservice.dto.BookingResponse;
import com.example.bookingservice.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/booking")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public BookingResponse create(@RequestBody @Validated BookingRequest request, Authentication authentication) {
        return bookingService.createBooking(request, authentication.getName());
    }

    @GetMapping("/booking/{id}")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public BookingResponse get(@PathVariable Long id, Authentication authentication) {
        return bookingService.getBooking(id, authentication.getName());
    }

    @GetMapping("/bookings")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<BookingResponse> list(Authentication authentication) {
        return bookingService.listBookings(authentication.getName());
    }

    @DeleteMapping("/booking/{id}")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public BookingResponse cancel(@PathVariable Long id, Authentication authentication) {
        return bookingService.cancel(id, authentication.getName());
    }
}
