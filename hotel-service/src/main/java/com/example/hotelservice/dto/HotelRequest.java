package com.example.hotelservice.dto;

import jakarta.validation.constraints.NotBlank;

public record HotelRequest(@NotBlank String name,
                           @NotBlank String address) {
}
