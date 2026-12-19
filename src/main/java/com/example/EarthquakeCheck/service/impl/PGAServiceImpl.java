package com.example.EarthquakeCheck.service.impl;

import com.example.EarthquakeCheck.DTO.PgaValueDTO;
import com.example.EarthquakeCheck.entity.PgaValue;
import com.example.EarthquakeCheck.repository.PgaValueRepository;
import com.example.EarthquakeCheck.service.PGAService;
import java.util.Comparator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PGAServiceImpl implements PGAService {

    // Tablo 0,1 derece aralikli; en yakin nokta her iki yonde en fazla 0,05 derece uzaktadir.
    private static final double SEARCH_RADIUS = 0.1;

    private final PgaValueRepository pgaValueRepository;

    /** En yakin tablo noktasi; konum tablonun kapsami disindaysa null. */
    @Override
    public PgaValueDTO getPGAValue(double latitude, double longitude) {
        return pgaValueRepository
                .findByLatitudeBetweenAndLongitudeBetween(
                        latitude - SEARCH_RADIUS, latitude + SEARCH_RADIUS,
                        longitude - SEARCH_RADIUS, longitude + SEARCH_RADIUS)
                .stream()
                .min(Comparator.comparingDouble(point -> squaredDistance(point, latitude, longitude)))
                .map(PgaValueDTO::new)
                .orElseGet(() -> {
                    if (pgaValueRepository.count() == 0) {
                        // Veri hic yuklenmemis: kullanicinin konumuyla ilgisi yok.
                        throw new ResponseStatusException(
                                HttpStatus.SERVICE_UNAVAILABLE, "Deprem tehlikesi verisi yuklenmemis.");
                    }
                    return null;
                });
    }

    private static double squaredDistance(PgaValue point, double latitude, double longitude) {
        double dLat = point.getLatitude() - latitude;
        double dLon = point.getLongitude() - longitude;
        return dLat * dLat + dLon * dLon;
    }
}
