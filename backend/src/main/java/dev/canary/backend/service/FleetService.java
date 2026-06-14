package dev.canary.backend.service;

import dev.canary.backend.dto.FleetSummaryDto;
import dev.canary.backend.dto.FleetTrendPoint;
import dev.canary.backend.dto.ServiceRiskDto;
import dev.canary.backend.model.RiskBand;
import dev.canary.backend.repository.SignalRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Fleet-wide rollups. Powers the top of the Overview dashboard.
 *
 * @author Saamarth Attray
 */
@Service
public class FleetService {

    private final RiskQueryService riskQuery;
    private final SignalRepository signals;

    public FleetService(RiskQueryService riskQuery, SignalRepository signals) {
        this.riskQuery = riskQuery;
        this.signals = signals;
    }

    public FleetSummaryDto summary(String tenantId) {
        List<ServiceRiskDto> services = riskQuery.allServices(tenantId);
        List<Integer> scores = services.stream()
            .map(ServiceRiskDto::getScore)
            .sorted()
            .collect(Collectors.toList());

        int alarm = (int) services.stream().filter(s -> s.getBand() == RiskBand.ALARM).count();
        int watch = (int) services.stream().filter(s -> s.getBand() == RiskBand.WATCH).count();
        int calm = (int) services.stream().filter(s -> s.getBand() == RiskBand.CALM).count();

        int median = scores.isEmpty() ? 0 : scores.get(scores.size() / 2);
        int p90 = percentile(scores, 0.9);

        long today = signals.countSince(tenantId, Instant.now().minus(24, ChronoUnit.HOURS));
        Instant lastIngestion = signals.findLastIngestion(tenantId).orElse(Instant.now());

        // Predicted-incident count: services projected to cross the alarm threshold in 72h.
        // Heuristic: any service already >= 65 and trending up.
        int predicted72h = (int) services.stream()
            .filter(s -> s.getScore() >= 65 && s.getDelta() > 0)
            .count();

        return FleetSummaryDto.builder()
            .totalServices(services.size())
            .alarmCount(alarm)
            .watchCount(watch)
            .calmCount(calm)
            .medianRisk(median)
            .p90Risk(p90)
            .predictedIncidents72h(predicted72h)
            .signalsIngestedToday(today)
            .lastIngestion(lastIngestion)
            .build();
    }

    /** Per-day fleet trend (median + p90) across all services. */
    public List<FleetTrendPoint> trend(String tenantId, int days) {
        List<ServiceRiskDto> services = riskQuery.allServices(tenantId);

        List<FleetTrendPoint> out = new ArrayList<>(days);
        for (int d = 0; d < days; d++) {
            final int day = d;
            // Pull the d-th day's risk across all services and compute order stats.
            List<Integer> daily = services.stream()
                .map(s -> day < s.getTrend().size() ? s.getTrend().get(day).getRisk() : 0)
                .sorted()
                .collect(Collectors.toList());

            int median = daily.isEmpty() ? 0 : daily.get(daily.size() / 2);
            int p90 = percentile(daily, 0.9);

            String date = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1 - d).toString();
            out.add(FleetTrendPoint.builder()
                .day(d)
                .date(date)
                .median(median)
                .p90(p90)
                .build());
        }
        return out;
    }

    /**
     * Order-statistic percentile that can never throw IndexOutOfBounds.
     * Expects a pre-sorted ascending list. Clamps the computed index into range,
     * so e.g. p90 of a 12-element list is a valid index rather than size().
     */
    private static int percentile(List<Integer> sorted, double q) {
        if (sorted == null || sorted.isEmpty()) return 0;
        int idx = (int) Math.floor(sorted.size() * q);
        if (idx >= sorted.size()) idx = sorted.size() - 1;
        if (idx < 0) idx = 0;
        return sorted.get(idx);
    }
}
