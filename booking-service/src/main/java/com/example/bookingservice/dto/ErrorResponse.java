package com.example.bookingservice.dto;

import java.time.OffsetDateTime;

public record ErrorResponse(String message, String path, OffsetDateTime timestamp) {
}
