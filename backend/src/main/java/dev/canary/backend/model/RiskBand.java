package dev.canary.backend.model;

/**
 * Risk band derived from a 0-100 score.
 * Thresholds are tenant-configurable; defaults defined in {@code application.yml}.
 *
 * @author Saamarth Attray
 */
public enum RiskBand {
    CALM,   // 0-39
    WATCH,  // 40-69
    ALARM;  // 70-100

    public static RiskBand of(int score) {
        if (score >= 70) return ALARM;
        if (score >= 40) return WATCH;
        return CALM;
    }
}
