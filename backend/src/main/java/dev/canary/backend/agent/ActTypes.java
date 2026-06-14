package dev.canary.backend.agent;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Map;

/**
 * Request/response types for /v1/act.
 * Actions: PAGE_ONCALL, DEFER_INCIDENT, REASSIGN_PR, OPEN_JIRA_TICKET, POST_SLACK_ALERT
 * @author Saamarth Attray
 */
public final class ActTypes {
    private ActTypes() {}

    public static final String PAGE_ONCALL      = "PAGE_ONCALL";
    public static final String DEFER_INCIDENT   = "DEFER_INCIDENT";
    public static final String REASSIGN_PR      = "REASSIGN_PR";
    public static final String OPEN_JIRA_TICKET = "OPEN_JIRA_TICKET";
    public static final String POST_SLACK_ALERT = "POST_SLACK_ALERT";

    public record ActRequest(
        @NotBlank String actionType,
        @NotBlank String serviceId,
        @NotNull  Map<String, String> params,
        String reason
    ) {}

    public record ActResponse(
        String actionType, String serviceId, boolean success,
        String outcome, String detail, String externalRef,
        Instant executedAt, Long auditId
    ) {}
}
