package com.example.hotelservice.config;

import com.example.hotelservice.entity.Hotel;
import com.example.hotelservice.entity.Room;
import com.example.hotelservice.repository.HotelRepository;
import com.example.hotelservice.repository.RoomRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;

    public DataInitializer(HotelRepository hotelRepository, RoomRepository roomRepository) {
        this.hotelRepository = hotelRepository;
        this.roomRepository = roomRepository;
    }

    @Override
    public void run(String... args) {
        if (hotelRepository.count() == 0) {
            Hotel city = new Hotel();
            city.setName("City Hotel");
            city.setAddress("Center Street 1");
            hotelRepository.save(city);

            Hotel sea = new Hotel();
            sea.setName("Sea View");
            sea.setAddress("Coast Avenue 10");
            hotelRepository.save(sea);

            saveRoom(city, "101");
            saveRoom(city, "102");
            saveRoom(sea, "201");
            saveRoom(sea, "202");
        }
    }

    private void saveRoom(Hotel hotel, String number) {
        Room room = new Room();
        room.setHotel(hotel);
        room.setNumber(number);
        room.setAvailable(true);
        room.setTimesBooked(0);
        roomRepository.save(room);
    }
}
