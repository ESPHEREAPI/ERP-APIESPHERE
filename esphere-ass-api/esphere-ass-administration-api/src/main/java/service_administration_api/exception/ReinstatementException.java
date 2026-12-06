package service_administration_api.exception;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public class ReinstatementException extends RuntimeException {
    private final int status;
    private final JsonNode details;
    private final Map<String, Object> parameters;
    public ReinstatementException(int status, String key) { this(status, key, null, Map.of()); }
    public ReinstatementException(int status, String key, JsonNode details, Map<String, Object> parameters) {
        super("REINSTATE." + key); this.status = status; this.details = details; this.parameters = parameters;
    }
    public int getStatus() { return status; }
    public JsonNode getDetails() { return details; }
    public Map<String,Object> getParameters() { return parameters; }
}
