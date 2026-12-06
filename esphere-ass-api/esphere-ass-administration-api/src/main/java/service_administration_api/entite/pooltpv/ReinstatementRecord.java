package service_administration_api.entite.pooltpv;

import jakarta.persistence.*;
import java.time.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="ZEN_REINSTATEMENTS") @Getter @Setter
public class ReinstatementRecord {
    @Id @GeneratedValue(strategy=GenerationType.SEQUENCE, generator="reinstate_seq")
    @SequenceGenerator(name="reinstate_seq", sequenceName="SEQ_REINSTATEMENTS", allocationSize=1)
    private Long id;
    @Version @Column(name="ROW_VERSION") private Long version;
    @Column(name="SOURCE_REFERENCE", nullable=false, unique=true, length=255) private String sourceReference;
    @Column(name="NEW_REFERENCE", length=255) private String newReference;
    @Column(name="ENDORSEMENT_REFERENCE", length=255) private String endorsementReference;
    @Column(name="LOCAL_PRODUCTION_ID") private Long localProductionId;
    @Column(name="OUTCOME", nullable=false, length=20) private String outcome;
    @Column(name="CONTRACT_STARTS_AT") private LocalDate contractStartsAt;
    @Column(name="CONTRACT_ENDS_AT") private LocalDate contractEndsAt;
    @Lob @Column(name="REQUEST_JSON") private String requestJson;
    @Lob @Column(name="RESPONSE_JSON") private String responseJson;
    @Column(name="CREATED_AT", nullable=false) private LocalDateTime createdAt;
    @Column(name="UPDATED_AT", nullable=false) private LocalDateTime updatedAt;
}
