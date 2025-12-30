package com.example.bookingservice.dto;

import com.example.bookingservice.entity.BookingStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record BookingResponse(Long id,
                              Long roomId,
                              LocalDate startDate,
                              LocalDate endDate,
                              BookingStatus status,
                              OffsetDateTime createdAt,
                              String requestId) {
}
