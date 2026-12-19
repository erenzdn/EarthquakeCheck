package com.example.EarthquakeCheck.service;

/**
 * On degerlendirme puani: 100'den, binanin kirilganligi ile konumdaki yer hareketinin carpimi dusulur.
 *
 * <p>Agirliklar temsilidir ve bir insaat muhendisi tarafindan onaylanmamistir. Degistirirken frontend'deki
 * "Nasil calisir" sayfasini da guncelleyin.
 */
public final class ScoringModel {

    private static final double LOW_PGA = 0.10;
    private static final double HIGH_PGA = 0.60;
    private static final double LOW_FACTOR = 0.6;
    private static final double HIGH_FACTOR = 1.4;

    private ScoringModel() {
    }

    /**
     * @param yearPoints yapim yilinin puana etkisi (her zaman eksi)
     * @param floorPoints kat sayisinin puana etkisi (her zaman eksi)
     * @param locationPoints konumun etkisi; sakin bolgede arti, tehlikeli bolgede eksi
     * @param score 100 + uc etkinin toplami
     */
    public record Score(int yearPoints, int floorPoints, int locationPoints, int score, String grade) {
    }

    /** @param pga DD-2 (50 yilda asilma olasiligi %10) en buyuk yer ivmesi, g cinsinden */
    public static Score evaluate(int yearBuilt, int floorCount, double pga) {
        int year = yearPenalty(yearBuilt);
        int floors = floorPenalty(floorCount);
        int score = (int) Math.round(100 - (year + floors) * locationFactor(pga));
        int location = score - (100 - year - floors);
        return new Score(-year, -floors, location, score, gradeOf(score));
    }

    // Deprem yonetmeliklerinin yururluk donemleri; frontend'deki eras.js ile ayni sinirlar.
    private static int yearPenalty(int yearBuilt) {
        if (yearBuilt < 1975) {
            return 45;
        }
        if (yearBuilt < 1998) {
            return 40;
        }
        if (yearBuilt < 2007) {
            return 22;
        }
        if (yearBuilt < 2019) {
            return 10;
        }
        return 5;
    }

    private static int floorPenalty(int floorCount) {
        if (floorCount > 10) {
            return 20;
        }
        if (floorCount >= 7) {
            return 14;
        }
        if (floorCount >= 4) {
            return 8;
        }
        return 3;
    }

    private static double locationFactor(double pga) {
        double position = Math.max(0, Math.min(1, (pga - LOW_PGA) / (HIGH_PGA - LOW_PGA)));
        return LOW_FACTOR + position * (HIGH_FACTOR - LOW_FACTOR);
    }

    private static String gradeOf(int score) {
        if (score >= 90) {
            return "A";
        }
        if (score >= 75) {
            return "B";
        }
        if (score >= 60) {
            return "C";
        }
        if (score >= 45) {
            return "D";
        }
        if (score >= 30) {
            return "E";
        }
        return "F";
    }
}
