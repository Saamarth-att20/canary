package dev.canary.backend.alert;

import dev.canary.backend.model.Alert;
import dev.canary.backend.model.RiskBand;
import dev.canary.backend.repository.TenantSecretRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Routes a created alert to its configured destinations.
 *
 *  ALARM  → Slack #canary-alerts AND PagerDuty incident
 *  WATCH  → Slack #canary-alerts (silent, no PD)
 *  CALM   → no dispatch (this method shouldn't be called for CALM)
 *
 * Per-tenant Slack webhook URLs and PagerDuty routing keys live in Secrets Manager.
 * Failures are logged and swallowed — alert delivery never blocks alert creation.
 *
 * @author Saamarth Attray
 */
@Component
public class AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AlertDispatcher.class);

    private final TenantSecretRepository secrets;
    private final RestClient http = RestClient.create();
    private final String dashboardBaseUrl;

    public AlertDispatcher(
        TenantSecretRepository secrets,
        @Value("${canary.dashboard.base-url:https://app.canary.dev}") String dashboardBaseUrl
    ) {
        this.secrets = secrets;
        this.dashboardBaseUrl = dashboardBaseUrl;
    }

    public void dispatch(Alert alert) {
        try {
            dispatchSlack(alert);
        } catch (Exception e) {
            log.error("Slack dispatch failed for alert {}", alert.getAlertId(), e);
        }
        if (alert.getSeverity() == RiskBand.ALARM) {
            try {
                dispatchPagerDuty(alert);
            } catch (Exception e) {
                log.error("PagerDuty dispatch failed for alert {}", alert.getAlertId(), e);
            }
        }
    }

    private void dispatchSlack(Alert alert) {
        // The Slack webhook URL is per-tenant (incoming webhook, not the API token).
        // Reuse {@link TenantSecretRepository#slackSecret} for the URL by convention.
        String webhookUrl = secrets.slackSecret(alert.getTenantId()).orElse(null);
        if (webhookUrl == null || !webhookUrl.startsWith("https://")) {
            log.debug("No Slack webhook configured for tenant {}", alert.getTenantId());
            return;
        }

        String color = switch (alert.getSeverity()) {
            case ALARM -> "#FF4D6D";
            case WATCH -> "#E8B339";
            case CALM  -> "#3FB37F";
        };

        Map<String, Object> payload = Map.of(
            "attachments", List.of(Map.of(
                "color", color,
                "title", String.format("%s · %s · %d/100",
                    alert.getSeverity(), alert.getServiceName(), alert.getScore()),
                "text", alert.getSummary() + "\n\n" + alert.getExplanation(),
                "footer", "Canary · " + dashboardBaseUrl + "/services/" + alert.getServiceId(),
                "ts", alert.getTriggeredAt().getEpochSecond()
            ))
        );

        http.post()
            .uri(webhookUrl)
            .header("content-type", "application/json")
            .body(payload)
            .retrieve()
            .toBodilessEntity();

        log.info("Slack alert dispatched: {}", alert.getAlertId());
    }

    private void dispatchPagerDuty(Alert alert) {
        String routingKey = secrets.pagerDutySecret(alert.getTenantId()).orElse(null);
        if (routingKey == null) {
            log.debug("No PagerDuty routing key for tenant {}", alert.getTenantId());
            return;
        }

        Map<String, Object> payload = Map.of(
            "routing_key", routingKey,
            "event_action", "trigger",
            "dedup_key", "canary-" + alert.getServiceId(),
            "payload", Map.of(
                "summary", alert.getSummary(),
                "source", alert.getServiceName(),
                "severity", alert.getSeverity() == RiskBand.ALARM ? "critical" : "warning",
                "custom_details", Map.of(
                    "score", alert.getScore(),
                    "explanation", alert.getExplanation(),
                    "factors", alert.getFactorIds()
                )
            ),
            "links", List.of(Map.of(
                "href", dashboardBaseUrl + "/services/" + alert.getServiceId(),
                "text", "View in Canary"
            ))
        );

        http.post()
            .uri("https://events.pagerduty.com/v2/enqueue")
            .header("content-type", "application/json")
            .body(payload)
            .retrieve()
            .toBodilessEntity();

        log.info("PagerDuty incident dispatched: {}", alert.getAlertId());
    }
}
