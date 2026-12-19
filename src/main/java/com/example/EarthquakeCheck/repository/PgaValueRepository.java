package com.example.EarthquakeCheck.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.example.EarthquakeCheck.entity.PgaValue;

@Repository
public interface PgaValueRepository extends JpaRepository<PgaValue, Long> {
    
    List<PgaValue> findByLatitudeBetweenAndLongitudeBetween(
            double minLatitude, double maxLatitude, double minLongitude, double maxLongitude);

    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM PgaValue")
    void deleteEverything();
} 