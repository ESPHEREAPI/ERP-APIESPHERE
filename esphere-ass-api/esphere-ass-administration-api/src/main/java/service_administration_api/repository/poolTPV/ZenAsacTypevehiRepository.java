/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package service_administration_api.repository.poolTPV;


import service_administration_api.entite.pooltpv.ZenAsacTypevehi;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ZenAsacTypevehiRepository extends JpaRepository<ZenAsacTypevehi, String> {

    Optional<ZenAsacTypevehi> findByCodeType(String codeType);

    @Query("SELECT t FROM ZenAsacTypevehi t WHERE UPPER(t.libeType) LIKE UPPER(CONCAT('%', :libelle, '%'))")
    List<ZenAsacTypevehi> findByLibeTypeContaining(String libelle);
}