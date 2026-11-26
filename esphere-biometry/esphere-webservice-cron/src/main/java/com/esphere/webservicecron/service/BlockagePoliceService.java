package com.esphere.webservicecron.service;

import com.esphere.webservicecron.entity.GestionActionHistory;
import com.esphere.webservicecron.repository.AdherentRepository;
import com.esphere.webservicecron.repository.AyantDroitRepository;
import com.esphere.webservicecron.repository.GestionActionHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class BlockagePoliceService {

    private final AdherentRepository adherentRepository;
    private final AyantDroitRepository ayantDroitRepository;
    private final GestionActionHistoryRepository actionHistoryRepository;

    /**
     * Bloque tous les membres actifs d'une police.
     * Seuls ceux avec statut='1' sont touchés — les déjà désactivés (bloque=false, statut='-1')
     * ne sont jamais modifiés et pourront être distingués lors du déblocage.
     */
    @Transactional
    public ResultatBlocage bloquerPolice(String police, String loginAdmin, String raison) {
        LocalDateTime now = LocalDateTime.now();

        int adherentsBloques = adherentRepository.bloquerParPolice(police, loginAdmin, raison, now);
        // Ayants droit APRES les adhérents : la sous-requête filtre ad.bloque=true (déjà posé)
        int ayantsDroitBloques = ayantDroitRepository.bloquerParPolice(police, loginAdmin, raison, now);

        log.info("[BLOCAGE] police={} par={} adherents={} ayantsDroit={} raison={}",
                police, loginAdmin, adherentsBloques, ayantsDroitBloques, raison);

        actionHistoryRepository.save(GestionActionHistory.builder()
                .typeAction(GestionActionHistory.BLOCAGE_POLICE)
                .operateur(loginAdmin).police(police).raison(raison)
                .nbAdherents(adherentsBloques).nbAyantsDroit(ayantsDroitBloques)
                .dateAction(now).succes(true).build());

        return new ResultatBlocage(adherentsBloques, ayantsDroitBloques);
    }

    /**
     * Débloque une police : remet statut='1' UNIQUEMENT pour ceux avec bloque=true.
     * Les adhérents désactivés individuellement (bloque=false) restent inchangés.
     */
    @Transactional
    public ResultatBlocage debloquerPolice(String police, String loginAdmin, String raison) {
        int adherentsDebloques = adherentRepository.debloquerParPolice(police);
        // Ayants droit APRES les adhérents : filtre sur a.bloque=true (indépendant du statut adhérent)
        int ayantsDroitDebloques = ayantDroitRepository.debloquerParPolice(police);

        log.info("[DEBLOCAGE] police={} par={} adherents={} ayantsDroit={} raison={}",
                police, loginAdmin, adherentsDebloques, ayantsDroitDebloques, raison);

        actionHistoryRepository.save(GestionActionHistory.builder()
                .typeAction(GestionActionHistory.DEBLOCAGE_POLICE)
                .operateur(loginAdmin).police(police).raison(raison)
                .nbAdherents(adherentsDebloques).nbAyantsDroit(ayantsDroitDebloques)
                .dateAction(LocalDateTime.now()).succes(true).build());

        return new ResultatBlocage(adherentsDebloques, ayantsDroitDebloques);
    }

    /**
     * Désactivation individuelle d'un adhérent.
     * Ne touche pas au flag bloque — uniquement les non-bloqués peuvent être
     * désactivés/réactivés individuellement.
     */
    @Transactional
    public boolean desactiverAdherent(String codeAdherent, String loginAdmin, String raison) {
        int nb = adherentRepository.desactiverAdherent(codeAdherent);
        boolean ok = nb > 0;
        log.info("[DESACTIVATION] code={} par={} raison={} ok={}", codeAdherent, loginAdmin, raison, ok);
        actionHistoryRepository.save(GestionActionHistory.builder()
                .typeAction(GestionActionHistory.DESACTIVATION_ADHERENT)
                .operateur(loginAdmin).codeAdherent(codeAdherent).raison(raison)
                .nbAdherents(nb).dateAction(LocalDateTime.now()).succes(ok).build());
        return ok;
    }

    @Transactional
    public boolean reactiverAdherent(String codeAdherent, String loginAdmin) {
        int nb = adherentRepository.reactiverAdherent(codeAdherent);
        boolean ok = nb > 0;
        log.info("[REACTIVATION] code={} par={} ok={}", codeAdherent, loginAdmin, ok);
        actionHistoryRepository.save(GestionActionHistory.builder()
                .typeAction(GestionActionHistory.REACTIVATION_ADHERENT)
                .operateur(loginAdmin).codeAdherent(codeAdherent)
                .nbAdherents(nb).dateAction(LocalDateTime.now()).succes(ok).build());
        return ok;
    }

    /** Indique si une police est actuellement bloquée (au moins 1 adhérent avec bloque=true). */
    @Transactional(readOnly = true)
    public boolean estBloquee(String police) {
        return adherentRepository.countByPoliceAndBloque(police, true) > 0;
    }

    public record ResultatBlocage(int adherentsTouches, int ayantsDroitTouches) {}
}
