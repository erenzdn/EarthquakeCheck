package com.example.EarthquakeCheck.DTO;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvaluationResponseDTO {
    private Long id;
    private String riskClass;
    private String message;
    private Integer safetyGradePercentage;
    private LocalDateTime evaluatedAt;

    // Notun gerekcesi: 100 + uc etki = safetyGradePercentage
    private Integer yearPoints;
    private Integer floorPoints;
    private Integer locationPoints;
    /** Konumdaki DD-2 en buyuk yer ivmesi (g). */
    private Double peakGroundAcceleration;
}
