package com.esphere.webservicecron.repository;

import com.esphere.webservicecron.entity.auth.UtilisateurAuth;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UtilisateurAuthRepository extends JpaRepository<UtilisateurAuth, Integer> {

    @Query("SELECT u FROM UtilisateurAuth u WHERE u.login = :login AND u.statut = '1' AND u.supprime = '-1'")
    Optional<UtilisateurAuth> findActifByLogin(@Param("login") String login);

    @Query("SELECT u FROM UtilisateurAuth u WHERE u.supprime = '-1'")
    Page<UtilisateurAuth> findAllNonSupprimes(Pageable pageable);

    @Query("""
        SELECT u FROM UtilisateurAuth u
        LEFT JOIN u.employe e
        LEFT JOIN e.profil p
        WHERE u.supprime = '-1'
          AND (:statut IS NULL OR u.statut = :statut)
          AND (:recherche IS NULL
               OR LOWER(u.login)  LIKE LOWER(CONCAT('%',:recherche,'%'))
               OR LOWER(u.nom)    LIKE LOWER(CONCAT('%',:recherche,'%'))
               OR LOWER(u.prenom) LIKE LOWER(CONCAT('%',:recherche,'%')))
          AND (:profil IS NULL OR LOWER(p.typeProfil) = LOWER(:profil))
        ORDER BY u.nom ASC, u.prenom ASC
        """)
    Page<UtilisateurAuth> rechercher(
            @Param("statut") String statut,
            @Param("recherche") String recherche,
            @Param("profil") String profil,
            Pageable pageable);

    @Modifying
    @Query("UPDATE UtilisateurAuth u SET u.statut = '-1' WHERE u.id = :id AND u.statut = '1'")
    int desactiver(@Param("id") Integer id);

    @Modifying
    @Query("UPDATE UtilisateurAuth u SET u.statut = '1' WHERE u.id = :id AND u.statut = '-1'")
    int reactiver(@Param("id") Integer id);

    @Modifying
    @Query("UPDATE UtilisateurAuth u SET u.motPasse = :hash WHERE u.id = :id")
    int changerMotPasse(@Param("id") Integer id, @Param("hash") String hash);
}
