package com.example.hotelservice.dto;

public record RoomResponse(Long id, Long hotelId, String number, boolean available, int timesBooked) {
}
