package com.example.hotelservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoomRequest(@NotNull Long hotelId,
                          @NotBlank String number,
                          boolean available) {
}
