/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package service_administration_api.repository.poolTPV;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import  service_administration_api.entite.pooltpv.ZenAsacGenre;

import java.util.List;
import java.util.Optional;

@Repository
public interface ZenAsacGenreRepository extends JpaRepository<ZenAsacGenre, String> {

    Optional<ZenAsacGenre> findByCodGenre(String codGenre);

    @Query("SELECT g FROM ZenAsacGenre g WHERE UPPER(g.libGenre) LIKE UPPER(CONCAT('%', :libelle, '%'))")
    List<ZenAsacGenre> findByLibGenreContaining(String libelle);
}
