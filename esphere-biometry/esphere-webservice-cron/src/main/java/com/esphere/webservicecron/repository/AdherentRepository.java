package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.Adherent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AdherentRepository extends JpaRepository<Adherent, String> {

    @Query("SELECT a FROM Adherent a WHERE a.statut = '1'")
    List<Adherent> findAllActifs();

    @Query("SELECT a FROM Adherent a WHERE a.police = :police")
    List<Adherent> findByPolice(@Param("police") String police);

    long countByPoliceAndStatut(String police, String statut);

    @Query("SELECT DISTINCT a.police FROM Adherent a WHERE a.police IS NOT NULL ORDER BY a.police")
    List<String> findDistinctPolices();

    /** Une ligne par période : les deux dates proviennent du même groupe. */
    @Query("""
        SELECT a.police, MIN(NULLIF(TRIM(a.souscripteur), '')), a.effetPolice, a.echeancePolice
        FROM Adherent a
        WHERE a.police IS NOT NULL AND (:police IS NULL OR a.police = :police)
        GROUP BY a.police, a.effetPolice, a.echeancePolice
        """)
    List<Object[]> trouverPeriodesPolice(@Param("police") String police);

    /** Comptage groupé (police, statut) en une seule requête pour toutes les polices. */
    @Query("SELECT a.police, a.statut, COUNT(a) FROM Adherent a GROUP BY a.police, a.statut")
    List<Object[]> countGroupedByPoliceAndStatut();

    /** Recherche paginée par police avec filtres optionnels. */
    @Query("""
        SELECT a FROM Adherent a
        WHERE a.police = :police
          AND (:statut IS NULL OR a.statut = :statut)
          AND (:recherche IS NULL OR LOWER(a.assurePrincipal) LIKE LOWER(CONCAT('%',:recherche,'%'))
               OR LOWER(a.matricule) LIKE LOWER(CONCAT('%',:recherche,'%')))
          AND (:tauxMin IS NULL OR a.taux >= :tauxMin)
          AND (:tauxMax IS NULL OR a.taux <= :tauxMax)
        ORDER BY a.assurePrincipal ASC
        """)
    Page<Adherent> findByPoliceFiltree(
            @Param("police") String police,
            @Param("statut") String statut,
            @Param("recherche") String recherche,
            @Param("tauxMin") Double tauxMin,
            @Param("tauxMax") Double tauxMax,
            Pageable pageable);

    @Query("SELECT DISTINCT a.groupe FROM Adherent a WHERE a.police = :police AND a.groupe IS NOT NULL ORDER BY a.groupe")
    List<Short> findGroupesByPolice(@Param("police") String police);

    // ── Blocage police ─────────────────────────────────────────────────────────

    /** Bloque tous les adhérents actifs d'une police (statut='1' → '-1', bloque=1). */
    @Modifying
    @Query("""
        UPDATE Adherent a SET
            a.statut = '-1',
            a.bloque = true,
            a.bloquePar = :login,
            a.dateBlocage = :now,
            a.raisonBlocage = :raison
        WHERE a.police = :police AND a.statut = '1'
        """)
    int bloquerParPolice(@Param("police") String police,
                         @Param("login") String login,
                         @Param("raison") String raison,
                         @Param("now") java.time.LocalDateTime now);

    /** Débloque uniquement ceux qui avaient été bloqués par action police (bloque=1). */
    @Modifying
    @Query("""
        UPDATE Adherent a SET
            a.statut = '1',
            a.bloque = false,
            a.bloquePar = null,
            a.dateBlocage = null,
            a.raisonBlocage = null
        WHERE a.police = :police AND a.bloque = true
        """)
    int debloquerParPolice(@Param("police") String police);

    /** Désactive individuellement un adhérent (sans toucher au flag bloque). */
    @Modifying
    @Query("UPDATE Adherent a SET a.statut = '-1' WHERE a.codeAdherent = :code AND a.bloque = false")
    int desactiverAdherent(@Param("code") String code);

    /** Réactive individuellement un adhérent (sans toucher au flag bloque). */
    @Modifying
    @Query("UPDATE Adherent a SET a.statut = '1' WHERE a.codeAdherent = :code AND a.bloque = false")
    int reactiverAdherent(@Param("code") String code);

    Optional<Adherent> findFirstByPoliceAndBloque(String police, Boolean bloque);

    long countByPoliceAndBloque(String police, Boolean bloque);
    @Query("SELECT MIN(TRIM(a.souscripteur)) FROM Adherent a WHERE a.police = :police AND TRIM(a.souscripteur) <> ''")
    String trouverSouscripteurPolice(@Param("police") String police);
}
