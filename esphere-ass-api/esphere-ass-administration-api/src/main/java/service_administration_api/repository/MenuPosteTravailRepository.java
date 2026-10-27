package service_administration_api.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import service_administration_api.entite.MenuPosteTravail;
import service_administration_api.entite.MenuPosteTravailId;

public interface MenuPosteTravailRepository extends JpaRepository<MenuPosteTravail, MenuPosteTravailId> {

    @Query("SELECT m FROM MenuPosteTravail m WHERE m.id.nomUtil = :nomUtil ORDER BY m.id.codeBran, m.id.codeMenu")
    List<MenuPosteTravail> findByNomUtil(@Param("nomUtil") String nomUtil);

    @Modifying
    @Transactional
    @Query("DELETE FROM MenuPosteTravail m WHERE m.id.nomUtil = :nomUtil")
    void deleteByNomUtil(@Param("nomUtil") String nomUtil);
}
