package service_administration_api.exception;

import java.util.Map;

/** Stable translation key and calculation details shared by web and mobile callers. */
public class TrailerRcException extends IllegalArgumentException {
    private final Map<String, Object> parameters;
    public TrailerRcException(String key) { this(key, Map.of()); }
    public TrailerRcException(String key, Map<String, Object> parameters) {
        super("CERT_FORM.TRAILER_RC." + key);
        this.parameters = parameters;
    }
    public Map<String, Object> getParameters() { return parameters; }
}
