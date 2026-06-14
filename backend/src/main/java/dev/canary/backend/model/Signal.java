package dev.canary.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

import java.time.Instant;
import java.util.Map;

/**
 * Normalized event from any source. Persisted to the Signals table.
 *
 * Partition key: {@code tenantId#serviceId} (high cardinality, even distribution)
 * Sort key:      ISO-8601 timestamp (for time-range queries within a service)
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@DynamoDbBean
public class Signal {

    private String signalId;
    private String tenantId;
    private String serviceId;
    private SignalSource source;
    private SignalType type;
    private String actor;
    private String target;
    private Instant timestamp;
    private Map<String, String> metadata;

    @DynamoDbPartitionKey
    @DynamoDbAttribute("pk")
    public String getPk() {
        return tenantId + "#" + (serviceId == null ? "unassigned" : serviceId);
    }

    public void setPk(String pk) {
        // Computed key; provided for the SDK mapper.
    }

    @DynamoDbSortKey
    @DynamoDbAttribute("sk")
    public String getSk() {
        return (timestamp == null ? Instant.now() : timestamp).toString() + "#" + signalId;
    }

    public void setSk(String sk) {
        // Computed key; provided for the SDK mapper.
    }
}
