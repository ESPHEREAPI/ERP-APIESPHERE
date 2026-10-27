/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package service_administration_api.repository.poolTPV;



import service_administration_api.entite.pooltpv.ZenAsacProf;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ZenAsacProfRepository extends JpaRepository<ZenAsacProf, String> {

    Optional<ZenAsacProf> findByCodeProf(String codeProf);

    @Query("SELECT p FROM ZenAsacProf p WHERE UPPER(p.libeProf) LIKE UPPER(CONCAT('%', :libelle, '%'))")
    List<ZenAsacProf> findByLibeProfContaining(String libelle);
}