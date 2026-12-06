package service_administration_api.DTO.pooltpv;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ReinstateRequest(
    @NotNull @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern="yyyy-MM-dd") @JsonProperty("ends_at") LocalDate endsAt,
    @NotNull @DecimalMin("0") @JsonProperty("net_premium") BigDecimal netPremium,
    @NotNull @DecimalMin("0") @JsonProperty("total_premium") BigDecimal totalPremium,
    @NotNull @DecimalMin("0") @JsonProperty("vat") BigDecimal vat) {}
