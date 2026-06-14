package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One hour bucket of developer activity for a service (24h window).
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HourlyActivityPoint {
    private int hour;
    private int commits;
    private int prs;
    private int reviews;
}
