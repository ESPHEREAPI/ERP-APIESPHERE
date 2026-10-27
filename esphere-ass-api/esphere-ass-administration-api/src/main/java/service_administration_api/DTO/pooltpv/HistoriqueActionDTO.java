package service_administration_api.DTO.pooltpv;

import java.time.LocalDateTime;

public record HistoriqueActionDTO(
    Long id,
    String certificateReference,
    String typeAction,
    String motifCode,
    String motifLibelle,
    String usernameExecutant,
    String nomExecutant,
    String profilExecutant,
    String officeCode,
    String statutAvant,
    String statutApres,
    String reponseApi,
    LocalDateTime dateAction
) {}
