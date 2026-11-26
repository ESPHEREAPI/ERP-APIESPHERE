package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.GestionActionHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface GestionActionHistoryRepository extends JpaRepository<GestionActionHistory, Long> {

    @Query("""
        SELECT h FROM GestionActionHistory h
        WHERE (:typeAction IS NULL OR h.typeAction = :typeAction)
          AND (:operateur IS NULL OR LOWER(h.operateur) LIKE LOWER(CONCAT('%', :operateur, '%')))
          AND (:police IS NULL OR h.police = :police)
          AND (:debut IS NULL OR h.dateAction >= :debut)
          AND (:fin IS NULL OR h.dateAction <= :fin)
        ORDER BY h.dateAction DESC
        """)
    Page<GestionActionHistory> rechercherAvecFiltres(
            @Param("typeAction") String typeAction,
            @Param("operateur") String operateur,
            @Param("police") String police,
            @Param("debut") LocalDateTime debut,
            @Param("fin") LocalDateTime fin,
            Pageable pageable);
}
