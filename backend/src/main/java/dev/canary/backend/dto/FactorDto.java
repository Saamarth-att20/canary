package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One row in the per-service factor breakdown.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FactorDto {
    /** Stable factor identifier (e.g. {@code pr_churn}). */
    private String id;
    /** Human-readable label (e.g. {@code "PR Churn"}). */
    private String name;
    /** Raw factor score (0-100), normalized against the baseline. */
    private int value;
    /** Standard deviations from baseline. */
    private double zScore;
    /** Weight applied in the overall risk computation (0-1). */
    private double weight;
    /** Weighted contribution to the final score ({@code value * weight}). */
    private double contribution;
}
