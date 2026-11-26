package com.esphere.webservicecron.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
public class AdherentListResponse {
    private String codeAdherent;
    private String assurePrincipal;
    private String matricule;
    private String sexe;
    private LocalDate naissance;
    private String telephone;
    private String ville;
    private Short groupe;
    private String statut;
    private boolean bloque;
    private Double taux;
}
