package service_administration_api.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import service_administration_api.entite.ProfilUser;

public interface ProfilUserRepository extends JpaRepository<ProfilUser, Integer> {

    @Query("SELECT p FROM ProfilUser p ORDER BY p.codeprof")
    List<ProfilUser> findAllOrdered();
}
