package com.example.hotelservice.controller;

import com.example.hotelservice.dto.HotelRequest;
import com.example.hotelservice.dto.HotelResponse;
import com.example.hotelservice.service.HotelManagementService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hotels")
public class HotelController {

    private final HotelManagementService hotelManagementService;

    public HotelController(HotelManagementService hotelManagementService) {
        this.hotelManagementService = hotelManagementService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public HotelResponse create(@RequestBody @Validated HotelRequest request) {
        return hotelManagementService.createHotel(request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<HotelResponse> list() {
        return hotelManagementService.list();
    }
}
