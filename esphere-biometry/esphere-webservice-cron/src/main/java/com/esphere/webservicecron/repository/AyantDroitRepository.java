package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.AyantDroit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface AyantDroitRepository extends JpaRepository<AyantDroit, String> {

    @Query("SELECT a FROM AyantDroit a WHERE a.statut = :statut")
    List<AyantDroit> findByStatut(@Param("statut") String statut);

    @Query("SELECT a.codeAyantDroit FROM AyantDroit a WHERE a.statut = '1'")
    List<String> findAllActiveIds();

    @Query("SELECT a.codeAyantDroit FROM AyantDroit a WHERE a.statut = '1' AND a.police = :police")
    List<String> findAllActiveIdsByPolice(@Param("police") String police);

    @Modifying
    @Transactional
    @Query("UPDATE AyantDroit a SET a.statut = '-1' WHERE a.codeAyantDroit IN :codes")
    int desactiverParCodes(@Param("codes") List<String> codes);

    long countByPoliceAndStatut(String police, String statut);

    /** Comptage groupé (police, statut) en une seule requête pour toutes les polices. */
    @Query("SELECT a.police, a.statut, COUNT(a) FROM AyantDroit a GROUP BY a.police, a.statut")
    List<Object[]> countGroupedByPoliceAndStatut();

    @Query("SELECT a FROM AyantDroit a WHERE a.adherent.codeAdherent = :codeAdherent ORDER BY a.nom ASC")
    List<AyantDroit> findByAdherentCode(@Param("codeAdherent") String codeAdherent);

    // ── Blocage police ─────────────────────────────────────────────────────────

    /**
     * Bloque les ayants droit APRÈS les adhérents.
     * La sous-requête filtre ad.bloque=true (déjà positionné par bloquerParPolice adhérent).
     */
    @Modifying
    @Query("""
        UPDATE AyantDroit a SET
            a.statut = '-1',
            a.bloque = true,
            a.bloquePar = :login,
            a.dateBlocage = :now,
            a.raisonBlocage = :raison
        WHERE a.adherent.codeAdherent IN (
            SELECT ad.codeAdherent FROM Adherent ad WHERE ad.police = :police AND ad.bloque = true
        )
        AND a.statut = '1'
        """)
    int bloquerParPolice(@Param("police") String police,
                         @Param("login") String login,
                         @Param("raison") String raison,
                         @Param("now") java.time.LocalDateTime now);

    /**
     * Débloque les ayants droit APRÈS les adhérents.
     * Filtre directement sur a.bloque=true — indépendant du statut adhérent déjà remis à '1'.
     */
    @Modifying
    @Query("""
        UPDATE AyantDroit a SET
            a.statut = '1',
            a.bloque = false,
            a.bloquePar = null,
            a.dateBlocage = null,
            a.raisonBlocage = null
        WHERE a.adherent.codeAdherent IN (
            SELECT ad.codeAdherent FROM Adherent ad WHERE ad.police = :police
        )
        AND a.bloque = true
        """)
    int debloquerParPolice(@Param("police") String police);
}
