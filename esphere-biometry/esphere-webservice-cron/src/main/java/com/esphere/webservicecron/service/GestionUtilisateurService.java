package com.esphere.webservicecron.service;

import com.esphere.webservicecron.dto.response.PageResponse;
import com.esphere.webservicecron.dto.response.UtilisateurResponse;
import com.esphere.webservicecron.repository.UtilisateurAuthRepository;
import com.esphere.webservicecron.security.CryptoLegacy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class GestionUtilisateurService {

    private final UtilisateurAuthRepository utilisateurRepository;

    @Transactional(readOnly = true)
    public PageResponse<UtilisateurResponse> rechercher(String statut, String recherche, String profil, Pageable pageable) {
        String statutFiltre   = (statut    != null && !statut.isBlank())    ? statut.trim()    : null;
        String rechercheFiltre= (recherche != null && !recherche.isBlank()) ? recherche.trim() : null;
        String profilFiltre   = (profil    != null && !profil.isBlank())    ? profil.trim()    : null;

        Page<UtilisateurResponse> page = utilisateurRepository
                .rechercher(statutFiltre, rechercheFiltre, profilFiltre, pageable)
                .map(UtilisateurResponse::new);

        return PageResponse.from(page);
    }

    @Transactional
    public boolean desactiver(Integer id, String loginAdmin) {
        int nb = utilisateurRepository.desactiver(id);
        if (nb > 0) log.info("[USER-DESACTIVATION] id={} par={}", id, loginAdmin);
        return nb > 0;
    }

    @Transactional
    public boolean reactiver(Integer id, String loginAdmin) {
        int nb = utilisateurRepository.reactiver(id);
        if (nb > 0) log.info("[USER-REACTIVATION] id={} par={}", id, loginAdmin);
        return nb > 0;
    }

    @Transactional
    public boolean changerMotPasse(Integer id, String nouveauMotPasse, String loginAdmin) {
        String hash = CryptoLegacy.loginBiometrie(nouveauMotPasse);
        int nb = utilisateurRepository.changerMotPasse(id, hash);
        if (nb > 0) log.info("[USER-MDP-CHANGE] id={} par={}", id, loginAdmin);
        return nb > 0;
    }
}
