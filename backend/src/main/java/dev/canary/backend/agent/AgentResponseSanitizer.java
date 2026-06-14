package dev.canary.backend.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Strips internal fields from JSON before it leaves any agent-facing endpoint.
 * @author Saamarth Attray
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentResponseSanitizer {

    private static final Set<String> BLOCKED = Set.of(
        "tenantId", "internalId", "rowId", "_class", "stackTrace",
        "exception", "password", "secret", "webhookSecret", "encryptedValue"
    );

    private final ObjectMapper objectMapper;

    public JsonNode sanitize(Object payload) {
        try {
            return strip(objectMapper.valueToTree(payload));
        } catch (Exception e) {
            log.error("Sanitizer error", e);
            return objectMapper.valueToTree(payload);
        }
    }

    private JsonNode strip(JsonNode node) {
        if (node.isObject()) {
            ObjectNode clean = objectMapper.createObjectNode();
            node.fields().forEachRemaining(e -> {
                if (!BLOCKED.contains(e.getKey())) clean.set(e.getKey(), strip(e.getValue()));
            });
            return clean;
        }
        if (node.isArray()) {
            var arr = objectMapper.createArrayNode();
            node.forEach(el -> arr.add(strip(el)));
            return arr;
        }
        return node;
    }
}
