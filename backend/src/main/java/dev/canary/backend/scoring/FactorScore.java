package dev.canary.backend.scoring;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One factor's contribution within a single risk-score snapshot.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FactorScore {
    private String factorId;
    private int value;
    private double zScore;
}
