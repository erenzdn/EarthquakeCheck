package com.example.EarthquakeCheck.service.impl;

import com.example.EarthquakeCheck.DTO.BuildingRequest;
import com.example.EarthquakeCheck.DTO.EvaluationResponseDTO;
import com.example.EarthquakeCheck.DTO.PgaValueDTO;
import com.example.EarthquakeCheck.model.Building;
import com.example.EarthquakeCheck.model.EvaluationResult;
import com.example.EarthquakeCheck.repository.BuildingRepository;
import com.example.EarthquakeCheck.repository.EvaluationResultRepository;
import com.example.EarthquakeCheck.service.EvaluationService;
import com.example.EarthquakeCheck.service.GeocodingService;
import com.example.EarthquakeCheck.service.GeocodingService.CoordinatePair;
import com.example.EarthquakeCheck.service.PGAService;
import com.example.EarthquakeCheck.service.ScoringModel;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Slf4j
@RequiredArgsConstructor
public class EvaluationServiceImpl implements EvaluationService {

    private final BuildingRepository buildingRepository;
    private final EvaluationResultRepository evaluationResultRepository;
    private final GeocodingService geocodingService;
    private final PGAService pgaService;

    @Override
    @Transactional
    public EvaluationResponseDTO evaluateBuilding(BuildingRequest request) {
        CoordinatePair location = resolveCoordinates(request);
        PgaValueDTO hazard = pgaService.getPGAValue(location.latitude(), location.longitude());
        if (hazard == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Bu konum için deprem tehlikesi verimiz yok. Haritadan Türkiye içinde bir yer seçin.");
        }

        ScoringModel.Score score =
                ScoringModel.evaluate(request.getYearBuilt(), request.getFloorCount(), hazard.getDd2());

        EvaluationResult savedResult = evaluationResultRepository.save(EvaluationResult.builder()
                .riskClass(score.grade())
                .message(buildRiskMessage(score.grade()))
                .safetyGradePercentage(score.score())
                .evaluatedAt(LocalDateTime.now())
                .building(buildingRepository.save(toBuildingEntity(request, location)))
                .build());
        log.info("Bina degerlendirmesi olusturuldu. resultId={}, riskClass={}", savedResult.getId(), score.grade());

        return EvaluationResponseDTO.builder()
                .id(savedResult.getId())
                .riskClass(savedResult.getRiskClass())
                .message(savedResult.getMessage())
                .safetyGradePercentage(savedResult.getSafetyGradePercentage())
                .evaluatedAt(savedResult.getEvaluatedAt())
                .yearPoints(score.yearPoints())
                .floorPoints(score.floorPoints())
                .locationPoints(score.locationPoints())
                .peakGroundAcceleration(hazard.getDd2())
                .build();
    }

    // Adres ve koordinat saklanir ama loglanmaz; sitedeki form ve SSS bunu ziyaretciye bildirir.
    private Building toBuildingEntity(BuildingRequest request, CoordinatePair location) {
        Building building = new Building();
        building.setAddress(request.getAddress());
        building.setLatitude(location.latitude());
        building.setLongitude(location.longitude());
        building.setFloorCount(request.getFloorCount());
        building.setBuildingType(request.getBuildingType());
        building.setYearBuilt(request.getYearBuilt());
        return building;
    }

    private CoordinatePair resolveCoordinates(BuildingRequest request) {
        if (request.getLatitude() != null && request.getLongitude() != null) {
            return new CoordinatePair(request.getLatitude(), request.getLongitude());
        }
        // Bulunamayan adres icin varsayilan konumla not vermek yaniltici olur.
        return geocodingService.getCoordinatesFromAddress(request.getAddress())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Bu adresi haritada bulamadık. Binanızı haritadan işaretleyin."));
    }

    private String buildRiskMessage(String riskClass) {
        return switch (riskClass) {
            case "A" -> "Yapım yılı, kat sayısı ve konum birlikte çok düşük riske işaret ediyor. "
                    + "Taşıyıcı sisteme dokunulmadığından emin olun.";
            case "B" -> "Yapım yılı, kat sayısı ve konum birlikte düşük riske işaret ediyor. "
                    + "Çatlak ya da tadilat gibi değişiklikleri izleyin.";
            case "C" -> "Orta düzeyde risk görünüyor. Bir inşaat mühendisinin binayı yerinde görmesi iyi olur.";
            case "D" -> "Risk ortanın üstünde. Bir inşaat mühendisinden yerinde inceleme isteyin.";
            case "E" -> "Yüksek risk görünüyor. Lisanslı bir kuruluştan resmi risk tespiti isteyin.";
            default -> "Çok yüksek risk görünüyor. Resmi risk tespiti için bekletmeden başvurun.";
        };
    }
}
