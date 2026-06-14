package dev.canary.backend.dto;

import dev.canary.backend.model.SignalSource;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A mapping from an external identifier to a Canary service, for the mapping editor.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceMappingDto {
    private SignalSource source;
    private String externalId;
    private String serviceId;
    private String serviceName;   // resolved for display
}
