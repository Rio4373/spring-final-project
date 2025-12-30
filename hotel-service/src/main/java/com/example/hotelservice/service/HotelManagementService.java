package com.example.hotelservice.service;

import com.example.hotelservice.dto.HotelRequest;
import com.example.hotelservice.dto.HotelResponse;
import com.example.hotelservice.entity.Hotel;
import com.example.hotelservice.exception.NotFoundException;
import com.example.hotelservice.repository.HotelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class HotelManagementService {

    private final HotelRepository hotelRepository;

    public HotelManagementService(HotelRepository hotelRepository) {
        this.hotelRepository = hotelRepository;
    }

    public HotelResponse createHotel(HotelRequest request) {
        Hotel hotel = new Hotel();
        hotel.setName(request.name());
        hotel.setAddress(request.address());
        hotelRepository.save(hotel);
        return toDto(hotel);
    }

    @Transactional(readOnly = true)
    public List<HotelResponse> list() {
        return hotelRepository.findAll().stream().map(this::toDto).toList();
    }

    public Hotel findById(Long hotelId) {
        return hotelRepository.findById(hotelId).orElseThrow(() -> new NotFoundException("Hotel not found"));
    }

    private HotelResponse toDto(Hotel hotel) {
        return new HotelResponse(hotel.getId(), hotel.getName(), hotel.getAddress());
    }
}
