package com.example.hotelservice.controller;

import com.example.hotelservice.dto.AvailabilityRequest;
import com.example.hotelservice.dto.AvailabilityResponse;
import com.example.hotelservice.dto.RoomRequest;
import com.example.hotelservice.dto.RoomResponse;
import com.example.hotelservice.service.RoomService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public RoomResponse create(@RequestBody @Validated RoomRequest request) {
        return roomService.createRoom(request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<RoomResponse> listAvailable(@RequestParam LocalDate startDate,
                                            @RequestParam LocalDate endDate) {
        return roomService.listAvailable(startDate, endDate);
    }

    @GetMapping("/recommend")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<RoomResponse> recommend(@RequestParam LocalDate startDate,
                                        @RequestParam LocalDate endDate) {
        return roomService.recommend(startDate, endDate);
    }

    @PostMapping("/{id}/confirm-availability")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public AvailabilityResponse confirm(@PathVariable Long id,
                                        @RequestBody @Validated AvailabilityRequest request) {
        return roomService.confirmAvailability(id, request);
    }

    @PostMapping("/{id}/release")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public AvailabilityResponse release(@PathVariable Long id,
                                        @RequestBody @Validated AvailabilityRequest request) {
        return roomService.release(id, request);
    }
}
