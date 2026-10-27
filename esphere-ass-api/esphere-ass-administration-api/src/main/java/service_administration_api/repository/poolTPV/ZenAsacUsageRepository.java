/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package service_administration_api.repository.poolTPV;



import service_administration_api.entite.pooltpv.ZenAsacUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ZenAsacUsageRepository extends JpaRepository<ZenAsacUsage, String> {

    Optional<ZenAsacUsage> findByCodeUsa(String codeUsa);

    @Query("SELECT u FROM ZenAsacUsage u WHERE UPPER(u.libeUsa) LIKE UPPER(CONCAT('%', :libelle, '%'))")
    List<ZenAsacUsage> findByLibeUsaContaining(String libelle);
}
