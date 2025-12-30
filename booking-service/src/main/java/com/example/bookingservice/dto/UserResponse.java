package com.example.bookingservice.dto;

import com.example.bookingservice.entity.Role;

public record UserResponse(Long id, String username, Role role) {
}
