package com.example.bookingservice.dto;

import java.time.LocalDate;

public record AvailabilityRequest(String requestId, String bookingId, LocalDate startDate, LocalDate endDate) {
}
