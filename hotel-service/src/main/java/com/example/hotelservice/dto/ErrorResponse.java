package com.example.hotelservice.dto;

import java.time.OffsetDateTime;

public record ErrorResponse(String message, String path, OffsetDateTime timestamp) {
}
