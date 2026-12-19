package com.example.EarthquakeCheck.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.EarthquakeCheck.DTO.BuildingRequest;
import com.example.EarthquakeCheck.DTO.EvaluationResponseDTO;
import com.example.EarthquakeCheck.DTO.PgaValueDTO;
import com.example.EarthquakeCheck.entity.PgaValue;
import com.example.EarthquakeCheck.model.Building;
import com.example.EarthquakeCheck.model.EvaluationResult;
import com.example.EarthquakeCheck.repository.BuildingRepository;
import com.example.EarthquakeCheck.repository.EvaluationResultRepository;
import com.example.EarthquakeCheck.service.GeocodingService;
import com.example.EarthquakeCheck.service.PGAService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EvaluationServiceImplTest {

    @Mock
    private BuildingRepository buildingRepository;

    @Mock
    private EvaluationResultRepository evaluationResultRepository;

    @Mock
    private GeocodingService geocodingService;

    @Mock
    private PGAService pgaService;

    @InjectMocks
    private EvaluationServiceImpl evaluationService;

    private static PgaValueDTO hazard(double dd2) {
        PgaValue value = new PgaValue();
        value.setDd2(dd2);
        return new PgaValueDTO(value);
    }

    private void acceptSaves() {
        when(buildingRepository.save(any(Building.class))).thenAnswer(call -> call.getArgument(0));
        when(evaluationResultRepository.save(any(EvaluationResult.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void usesHazardAtGeocodedLocationAndExplainsScore() {
        acceptSaves();
        when(geocodingService.getCoordinatesFromAddress("Moda"))
                .thenReturn(Optional.of(new GeocodingService.CoordinatePair(40.98, 29.02)));
        when(pgaService.getPGAValue(40.98, 29.02)).thenReturn(hazard(0.445));

        EvaluationResponseDTO response =
                evaluationService.evaluateBuilding(new BuildingRequest(1987, 6, "Moda", null, null, null));

        assertEquals("D", response.getRiskClass());
        assertEquals(45, response.getSafetyGradePercentage());
        assertEquals(-40, response.getYearPoints());
        assertEquals(-8, response.getFloorPoints());
        assertEquals(-7, response.getLocationPoints());
        assertEquals(0.445, response.getPeakGroundAcceleration());
    }

    @Test
    void neverStoresAddressOrCoordinates() {
        acceptSaves();
        when(pgaService.getPGAValue(41.0, 29.0)).thenReturn(hazard(0.4));

        evaluationService.evaluateBuilding(new BuildingRequest(2000, 5, "Gizli adres", "Konut", 41.0, 29.0));

        ArgumentCaptor<Building> saved = ArgumentCaptor.forClass(Building.class);
        verify(buildingRepository).save(saved.capture());
        assertNull(saved.getValue().getAddress());
        assertNull(saved.getValue().getLatitude());
        assertNull(saved.getValue().getLongitude());
    }

    @Test
    void rejectsUnknownAddressInsteadOfGuessing() {
        when(geocodingService.getCoordinatesFromAddress(any())).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> evaluationService.evaluateBuilding(new BuildingRequest(2000, 5, "asdf", null, null, null)));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, error.getStatusCode());
        verify(evaluationResultRepository, never()).save(any());
    }

    @Test
    void rejectsLocationOutsideHazardTable() {
        when(pgaService.getPGAValue(anyDouble(), anyDouble())).thenReturn(null);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> evaluationService.evaluateBuilding(new BuildingRequest(2000, 5, null, null, 51.5, 0.1)));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, error.getStatusCode());
    }
}
