package dev.canary.backend.soc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class SocModels {
    private SocModels() {}

    public record SocSummary(
        int openAlerts,
        int criticalCases,
        int pendingApprovals,
        int automatedActions,
        int meanTriageMinutes,
        int toolsConnected,
        List<TimelinePoint> timeline
    ) {}

    public record TimelinePoint(String time, int alerts, int cases, int actions) {}

    public record ToolConnection(
        String id,
        String name,
        String type,
        String category,
        String status,
        String lastSync,
        String baseUrl,
        String query,
        int pollingIntervalSeconds,
        boolean credentialConfigured,
        List<String> capabilities
    ) {}

    public record ToolConnectionRequest(
        String name,
        String category,
        String type,
        String baseUrl,
        String apiToken,
        String query,
        Integer pollingIntervalSeconds,
        List<String> capabilities
    ) {}

    public record ToolTestResult(
        String id,
        String status,
        String message,
        Instant testedAt
    ) {}

    public record ToolSyncResult(
        String id,
        String status,
        String message,
        int alertsCreated,
        Instant syncedAt
    ) {}

    public record AlertIngestRequest(
        String title,
        String severity,
        String source,
        String entity,
        String entityType,
        Integer confidence,
        String recommendedAction,
        Map<String, String> metadata
    ) {}

    public record SocAlert(
        String id,
        String title,
        String severity,
        String status,
        String source,
        String entity,
        String entityType,
        int confidence,
        Instant createdAt,
        List<String> correlatedTools,
        String recommendedAction,
        Map<String, String> metadata
    ) {}

    public record SocCase(
        String id,
        SocAlert alert,
        String analystSummary,
        String blastRadius,
        List<EvidenceItem> evidence,
        List<ActionPlan> plan,
        List<String> questionsForHuman
    ) {}

    public record EvidenceItem(String tool, String label, String detail, String observedAt) {}

    public record ActionPlan(
        String id,
        String label,
        String tool,
        String risk,
        String mode,
        String status,
        String detail
    ) {}

    public record ActionRequest(String actionId, String decision, String note) {}

    public record ActionResult(
        String actionId,
        String status,
        String message,
        Map<String, Object> toolResult,
        Instant executedAt
    ) {}
}
