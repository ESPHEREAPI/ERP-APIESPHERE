package com.esphere.webservicecron.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class AdherentDetailResponse {
    // Infos adhérent
    private String codeAdherent;
    private String assurePrincipal;
    private String matricule;
    private String sexe;
    private LocalDate naissance;
    private String telephone;
    private String ville;
    private String souscripteur;
    private String police;
    private Short groupe;
    private LocalDate effetPolice;
    private LocalDate echeancePolice;
    private LocalDate echeancePoliceRecente;
    private Double taux;
    private Double plafondAssurep;
    private Double consAp;
    private String statut;
    private LocalDateTime dateEnrole;

    // Ayants droit
    private List<AyantDroitResponse> ayantsDroit;

    // Taux de prestation du groupe
    private List<TauxPrestationResponse> tauxPrestation;

    @Data
    @Builder
    public static class AyantDroitResponse {
        private String codeAyantDroit;
        private String nom;
        private String sexe;
        private LocalDate naissance;
        private String lienPare;
        private String telephone;
        private String statut;
    }

    @Data
    @Builder
    public static class TauxPrestationResponse {
        private String typePrestationId;
        private String nomTypePrestation;
        private Integer taux;
        private Float plafond;
    }
}
