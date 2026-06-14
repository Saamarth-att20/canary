package dev.canary.backend.controller;

import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.dto.AlertDto;
import dev.canary.backend.dto.FleetSummaryDto;
import dev.canary.backend.dto.FleetTrendPoint;
import dev.canary.backend.dto.ServiceRiskDto;
import dev.canary.backend.exception.ResourceNotFoundException;
import dev.canary.backend.service.AlertService;
import dev.canary.backend.service.CommitRiskAnalyzer;
import dev.canary.backend.service.FleetService;
import dev.canary.backend.service.RiskQueryService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read API consumed by the React dashboard.
 *
 * The tenant is taken from the authenticated principal — i.e. from the verified
 * JWT — NOT from any client-supplied header. A user can therefore only ever read
 * their own tenant's data; there is no way to assert a different tenant id.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1")
public class RestApiController {

    private final FleetService fleetService;
    private final RiskQueryService riskQueryService;
    private final AlertService alertService;
    private final CommitRiskAnalyzer commitRiskAnalyzer;

    public RestApiController(
        FleetService fleetService,
        RiskQueryService riskQueryService,
        AlertService alertService,
        ObjectProvider<CommitRiskAnalyzer> commitRiskAnalyzer
    ) {
        this.fleetService = fleetService;
        this.riskQueryService = riskQueryService;
        this.alertService = alertService;
        this.commitRiskAnalyzer = commitRiskAnalyzer.getIfAvailable();
    }

    @GetMapping("/fleet/summary")
    public FleetSummaryDto fleetSummary(@AuthenticationPrincipal AuthPrincipal me) {
        return fleetService.summary(me.tenantId());
    }

    @GetMapping("/fleet/trend")
    public List<FleetTrendPoint> fleetTrend(@AuthenticationPrincipal AuthPrincipal me) {
        return fleetService.trend(me.tenantId(), 30);
    }

    @GetMapping("/services")
    public List<ServiceRiskDto> services(@AuthenticationPrincipal AuthPrincipal me) {
        return riskQueryService.allServices(me.tenantId());
    }

    @GetMapping("/services/{serviceId}")
    public ServiceRiskDto service(
        @AuthenticationPrincipal AuthPrincipal me,
        @PathVariable String serviceId
    ) {
        return riskQueryService.service(me.tenantId(), serviceId)
            .orElseThrow(() -> new ResourceNotFoundException("Service not found: " + serviceId));
    }

    @GetMapping("/services/{serviceId}/analysis")
    public CommitRiskAnalyzer.AnalysisResult analysis(
        @AuthenticationPrincipal AuthPrincipal me,
        @PathVariable String serviceId
    ) {
        if (commitRiskAnalyzer == null) {
            return new CommitRiskAnalyzer.AnalysisResult(
                serviceId,
                List.of(),
                "Analysis is available when running with the postgres profile.",
                false
            );
        }
        return commitRiskAnalyzer.analyse(me.tenantId(), serviceId);
    }

    @GetMapping("/alerts")
    public List<AlertDto> alerts(@AuthenticationPrincipal AuthPrincipal me) {
        return alertService.recent(me.tenantId(), 50);
    }
}
