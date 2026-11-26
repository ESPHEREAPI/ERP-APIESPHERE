package com.esphere.webservicecron.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TauxPrestationFiltreResponse {
    private Integer id;
    private String typePrestationId;
    private String nomTypePrestation;
    private String police;
    private short groupe;
    private Integer taux;
    private Float plafond;
}
