package dev.canary.backend.dto;

import dev.canary.backend.model.SignalSource;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Integration as shown in the Settings → Integrations UI.
 *
 * The {@code webhookUrl} is the full URL the customer pastes into the external
 * tool. The {@code secret} is only returned at creation time and on explicit
 * "reveal" — list responses omit it.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IntegrationDto {
    private SignalSource source;
    private String status;
    private String webhookUrl;
    private String secret;        // null in list responses
    private Instant createdAt;
    private Instant lastEventAt;
    private long eventCount;
    private int mappingCount;
}
