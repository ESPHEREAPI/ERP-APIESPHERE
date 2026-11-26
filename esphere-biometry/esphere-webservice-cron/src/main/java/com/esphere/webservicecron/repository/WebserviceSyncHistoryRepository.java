package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.WebserviceSyncHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WebserviceSyncHistoryRepository extends JpaRepository<WebserviceSyncHistory, Long> {

    Page<WebserviceSyncHistory> findAllByOrderByDateDebutDesc(Pageable pageable);

    List<WebserviceSyncHistory> findTop10ByOrderByDateDebutDesc();

    Page<WebserviceSyncHistory> findByTypeSynchronisationOrderByDateDebutDesc(
            String typeSynchronisation, Pageable pageable);

    Optional<WebserviceSyncHistory> findTopByTypeSynchronisationOrderByDateDebutDesc(String typeSynchronisation);

    Page<WebserviceSyncHistory> findByDateDebutBetweenOrderByDateDebutDesc(
            LocalDateTime debut, LocalDateTime fin, Pageable pageable);

    Page<WebserviceSyncHistory> findByTypeSynchronisationAndDateDebutBetweenOrderByDateDebutDesc(
            String typeSynchronisation, LocalDateTime debut, LocalDateTime fin, Pageable pageable);

    long countByStatut(String statut);

    long countByDateDebutAfter(LocalDateTime depuis);

    long countByDeclencheurAndDateDebutAfter(String declencheur, LocalDateTime depuis);

    @Query("""
        SELECT h FROM WebserviceSyncHistory h
        WHERE (:type IS NULL OR h.typeSynchronisation = :type)
          AND (:declencheur IS NULL OR h.declencheur = :declencheur)
          AND (:police IS NULL OR h.policeFiltre = :police)
          AND (:debut IS NULL OR h.dateDebut >= :debut)
          AND (:fin IS NULL OR h.dateDebut <= :fin)
        ORDER BY h.dateDebut DESC
        """)
    Page<WebserviceSyncHistory> rechercherAvecFiltres(
            @Param("type") String type,
            @Param("declencheur") String declencheur,
            @Param("police") String police,
            @Param("debut") LocalDateTime debut,
            @Param("fin") LocalDateTime fin,
            Pageable pageable);
}
