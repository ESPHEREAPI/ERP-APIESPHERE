package com.esphere.webservicecron.service;

import com.esphere.webservicecron.dto.response.AdherentDetailResponse;
import com.esphere.webservicecron.dto.response.AdherentDetailResponse.AyantDroitResponse;
import com.esphere.webservicecron.dto.response.AdherentDetailResponse.TauxPrestationResponse;
import com.esphere.webservicecron.dto.response.AdherentListResponse;
import com.esphere.webservicecron.dto.response.PageResponse;
import com.esphere.webservicecron.dto.response.TauxPrestationFiltreResponse;
import com.esphere.webservicecron.entity.Adherent;
import com.esphere.webservicecron.entity.AyantDroit;
import com.esphere.webservicecron.entity.TauxPrestation;
import com.esphere.webservicecron.entity.TypePrestation;
import com.esphere.webservicecron.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ConsultationService {

    private final AdherentRepository adherentRepository;
    private final PoliceStatusService policeStatusService;
    private final AyantDroitRepository ayantDroitRepository;
    private final TauxPrestationRepository tauxPrestationRepository;
    private final TypePrestationRepository typePrestationRepository;

    @Transactional(readOnly = true)
    public PageResponse<AdherentListResponse> rechercherAdherents(
            String police, String statut, String recherche,
            Double tauxMin, Double tauxMax, Pageable pageable) {

        String statutFiltre = (statut != null && !statut.isBlank()) ? statut.trim() : null;
        String rechercheFiltre = (recherche != null && !recherche.isBlank()) ? recherche.trim() : null;

        Page<Adherent> page = adherentRepository.findByPoliceFiltree(
                police, statutFiltre, rechercheFiltre, tauxMin, tauxMax, pageable);

        return PageResponse.from(page.map(this::toListResponse));
    }

    @Transactional(readOnly = true)
    public Optional<AdherentDetailResponse> obtenirDetailAdherent(String codeAdherent) {
        return adherentRepository.findById(codeAdherent).map(adherent -> {
            List<AyantDroit> ayantsDroit = ayantDroitRepository.findByAdherentCode(codeAdherent);

            List<TauxPrestation> tauxList = (adherent.getPolice() != null && adherent.getGroupe() != null)
                    ? tauxPrestationRepository.findFiltres(
                            adherent.getPolice(), adherent.getGroupe(), null, (Integer) null, (Integer) null)
                    : List.of();

            Map<String, String> nomTypes = typePrestationRepository.findAll()
                    .stream().collect(Collectors.toMap(TypePrestation::getId, TypePrestation::getNom));

            return AdherentDetailResponse.builder()
                    .codeAdherent(adherent.getCodeAdherent())
                    .assurePrincipal(adherent.getAssurePrincipal())
                    .matricule(adherent.getMatricule())
                    .sexe(adherent.getSexe())
                    .naissance(adherent.getNaissance())
                    .telephone(adherent.getTelephone())
                    .ville(adherent.getVille())
                    .souscripteur(adherent.getSouscripteur())
                    .police(adherent.getPolice())
                    .groupe(adherent.getGroupe())
                    .effetPolice(adherent.getEffetPolice())
                    .echeancePolice(adherent.getEcheancePolice())
                    .echeancePoliceRecente(policeStatusService.obtenirEcheancePolice(adherent.getPolice()))
                    .taux(adherent.getTaux())
                    .plafondAssurep(adherent.getPlafondAssurep())
                    .consAp(adherent.getConsAp())
                    .statut(adherent.getStatut())
                    .dateEnrole(adherent.getDateEnrole())
                    .ayantsDroit(ayantsDroit.stream().map(a -> AyantDroitResponse.builder()
                            .codeAyantDroit(a.getCodeAyantDroit())
                            .nom(a.getNom())
                            .sexe(a.getSexe())
                            .naissance(a.getNaissance())
                            .lienPare(a.getLienPare())
                            .telephone(a.getTelephone())
                            .statut(a.getStatut())
                            .build()).toList())
                    .tauxPrestation(tauxList.stream().map(t -> TauxPrestationResponse.builder()
                            .typePrestationId(t.getTypePrestationId())
                            .nomTypePrestation(nomTypes.getOrDefault(t.getTypePrestationId(), t.getTypePrestationId()))
                            .taux(t.getTaux())
                            .plafond(t.getPlafond())
                            .build()).toList())
                    .build();
        });
    }

    @Transactional(readOnly = true)
    public List<TauxPrestationFiltreResponse> rechercherTauxPrestation(
            String police, Short groupe, String typeId, Integer tauxMin, Integer tauxMax) {

        String policeFiltre = (police != null && !police.isBlank()) ? police.trim() : null;
        String typeFiltre = (typeId != null && !typeId.isBlank()) ? typeId.trim() : null;

        Map<String, String> nomTypes = typePrestationRepository.findAll()
                .stream().collect(Collectors.toMap(TypePrestation::getId, TypePrestation::getNom));

        return tauxPrestationRepository.findFiltres(policeFiltre, groupe, typeFiltre, tauxMin, tauxMax)
                .stream().map(t -> TauxPrestationFiltreResponse.builder()
                        .id(t.getId())
                        .typePrestationId(t.getTypePrestationId())
                        .nomTypePrestation(nomTypes.getOrDefault(t.getTypePrestationId(), t.getTypePrestationId()))
                        .police(t.getPolice())
                        .groupe(t.getGroupe())
                        .taux(t.getTaux())
                        .plafond(t.getPlafond())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> obtenirListePolices() {
        return adherentRepository.findDistinctPolices();
    }

    @Transactional(readOnly = true)
    public List<TypePrestation> obtenirTypesPrestation() {
        return typePrestationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public String obtenirSouscripteurPolice(String police) {
        return adherentRepository.trouverSouscripteurPolice(police);
    }

    private AdherentListResponse toListResponse(Adherent a) {
        return AdherentListResponse.builder()
                .codeAdherent(a.getCodeAdherent())
                .assurePrincipal(a.getAssurePrincipal())
                .matricule(a.getMatricule())
                .sexe(a.getSexe())
                .naissance(a.getNaissance())
                .telephone(a.getTelephone())
                .ville(a.getVille())
                .groupe(a.getGroupe())
                .statut(a.getStatut())
                .bloque(Boolean.TRUE.equals(a.getBloque()))
                .taux(a.getTaux())
                .build();
    }
}
