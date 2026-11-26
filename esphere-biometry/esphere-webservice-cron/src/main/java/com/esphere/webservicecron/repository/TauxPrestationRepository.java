package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.TauxPrestation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TauxPrestationRepository extends JpaRepository<TauxPrestation, Integer> {

    Optional<TauxPrestation> findByTypePrestationIdAndPoliceAndGroupe(
            String typePrestationId, String police, short groupe);

    @Query("""
        SELECT t FROM TauxPrestation t
        WHERE (:police IS NULL OR t.police = :police)
          AND (:groupe IS NULL OR t.groupe = :groupe)
          AND (:typeId IS NULL OR t.typePrestationId = :typeId)
          AND (:tauxMin IS NULL OR t.taux >= :tauxMin)
          AND (:tauxMax IS NULL OR t.taux <= :tauxMax)
        ORDER BY t.police ASC, t.groupe ASC, t.typePrestationId ASC
        """)
    List<TauxPrestation> findFiltres(
            @Param("police") String police,
            @Param("groupe") Short groupe,
            @Param("typeId") String typeId,
            @Param("tauxMin") Integer tauxMin,
            @Param("tauxMax") Integer tauxMax);

    @Query("SELECT DISTINCT t.police FROM TauxPrestation t WHERE t.police IS NOT NULL ORDER BY t.police")
    List<String> findDistinctPolices();

    @Query("SELECT DISTINCT t.groupe FROM TauxPrestation t WHERE t.police = :police ORDER BY t.groupe")
    List<Short> findGroupesByPolice(@Param("police") String police);
}
