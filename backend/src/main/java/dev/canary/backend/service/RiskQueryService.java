package dev.canary.backend.service;

import dev.canary.backend.dto.FactorDto;
import dev.canary.backend.dto.ServiceRiskDto;
import dev.canary.backend.dto.TrendPoint;
import dev.canary.backend.model.RiskBand;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.repository.RiskScoreRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import dev.canary.backend.scoring.FactorCatalog;
import dev.canary.backend.scoring.FactorScore;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Read-side service that hydrates per-service risk views from the score store.
 *
 * @author Saamarth Attray
 */
@Service
public class RiskQueryService {

    private final ServiceMetaRepository serviceRepo;
    private final RiskScoreRepository scoreRepo;
    private final FactorCatalog factors;

    public RiskQueryService(
        ServiceMetaRepository serviceRepo,
        RiskScoreRepository scoreRepo,
        FactorCatalog factors
    ) {
        this.serviceRepo = serviceRepo;
        this.scoreRepo = scoreRepo;
        this.factors = factors;
    }

    public List<ServiceRiskDto> allServices(String tenantId) {
        return serviceRepo.findAllForTenant(tenantId).stream()
            .map(s -> toDto(tenantId, s))
            .sorted(Comparator.comparingInt(ServiceRiskDto::getScore).reversed())
            .collect(Collectors.toList());
    }

    public Optional<ServiceRiskDto> service(String tenantId, String serviceId) {
        return serviceRepo.findOne(tenantId, serviceId)
            .map(s -> toDto(tenantId, s));
    }

    private ServiceRiskDto toDto(String tenantId, ServiceMeta meta) {
        Optional<RiskScore> latest = scoreRepo.findLatest(tenantId, meta.getServiceId());
        int score = latest.map(RiskScore::getOverallScore).orElse(0);
        Instant updated = latest.map(RiskScore::getComputedAt).orElse(Instant.now());

        List<FactorDto> factorDtos = latest
            .map(rs -> rs.getFactors().stream()
                .map(this::toFactorDto)
                .sorted(Comparator.comparingDouble(FactorDto::getContribution).reversed())
                .collect(Collectors.toList()))
            .orElseGet(List::of);

        List<TrendPoint> trend = buildTrend(tenantId, meta.getServiceId(), 30);
        int sevenDayAgo = trend.size() >= 8 ? trend.get(trend.size() - 8).getRisk() : score;

        String topFactor = factorDtos.isEmpty() ? "—" : factorDtos.get(0).getName();

        return ServiceRiskDto.builder()
            .id(meta.getServiceId())
            .name(meta.getName())
            .team(meta.getTeam())
            .score(score)
            .band(RiskBand.of(score))
            .delta(score - sevenDayAgo)
            .topFactor(topFactor)
            .factors(factorDtos)
            .trend(trend)
            .hourly(scoreRepo.hourlyActivity(tenantId, meta.getServiceId()))
            .lastUpdated(updated)
            .build();
    }

    private FactorDto toFactorDto(FactorScore fs) {
        var def = factors.byId(fs.getFactorId());
        return FactorDto.builder()
            .id(fs.getFactorId())
            .name(def.getName())
            .value(fs.getValue())
            .zScore(fs.getZScore())
            .weight(def.getWeight())
            .contribution(fs.getValue() * def.getWeight())
            .build();
    }

    private List<TrendPoint> buildTrend(String tenantId, String serviceId, int days) {
        Instant from = Instant.now().minus(days, ChronoUnit.DAYS);
        List<RiskScore> history = scoreRepo.findRange(tenantId, serviceId, from, Instant.now());

        // Bucket by date; emit one TrendPoint per day with the median score.
        return java.util.stream.IntStream.range(0, days)
            .mapToObj(i -> {
                LocalDate d = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1 - i);
                int risk = history.stream()
                    .filter(r -> r.getComputedAt().atZone(ZoneOffset.UTC).toLocalDate().equals(d))
                    .mapToInt(RiskScore::getOverallScore)
                    .sorted()
                    .findFirst()
                    .orElse(0);
                return TrendPoint.builder()
                    .day(i)
                    .date(d.toString())
                    .risk(risk)
                    .build();
            })
            .collect(Collectors.toList());
    }
}
