package com.example.EarthquakeCheck.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScoringModelTest {

    // PGA degerleri paramPga.xlsx DD2 sutunundan.
    @ParameterizedTest(name = "{0}: {1}, {2} kat -> {4}")
    @CsvSource({
            "Kadikoy, 2022, 3, 0.445, A",
            "Kadikoy, 2022, 8, 0.445, B",
            "Konya, 1987, 3, 0.135, C",
            "Izmir, 2002, 5, 0.459, C",
            "Kadikoy, 1987, 6, 0.445, D",
            "Avcilar, 1987, 6, 0.577, E",
            "Bingol, 1987, 8, 0.644, F"
    })
    void coversEveryGrade(String city, int year, int floors, double pga, String grade) {
        assertEquals(grade, ScoringModel.evaluate(year, floors, pga).grade());
    }

    @Test
    void contributionsAlwaysAddUpToScore() {
        for (int year : new int[] {1900, 1974, 1975, 1997, 1998, 2006, 2007, 2018, 2019, 2026}) {
            for (int floors = 0; floors <= 150; floors++) {
                for (double pga = 0; pga <= 1; pga += 0.03) {
                    ScoringModel.Score s = ScoringModel.evaluate(year, floors, pga);
                    assertEquals(s.score(), 100 + s.yearPoints() + s.floorPoints() + s.locationPoints());
                    assertTrue(s.score() >= 0 && s.score() <= 100);
                }
            }
        }
    }

    @Test
    void newerCodeNeverScoresLower() {
        int previous = 0;
        for (int year : new int[] {1974, 1975, 1998, 2007, 2019}) {
            int score = ScoringModel.evaluate(year, 5, 0.4).score();
            assertTrue(score > previous);
            previous = score;
        }
    }

    @Test
    void sameBuildingScoresLowerWhereGroundShakesMore() {
        assertTrue(ScoringModel.evaluate(1990, 5, 0.6).score() < ScoringModel.evaluate(1990, 5, 0.15).score());
    }
}
