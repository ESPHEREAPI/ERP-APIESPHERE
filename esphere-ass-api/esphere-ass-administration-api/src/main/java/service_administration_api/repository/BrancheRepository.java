package service_administration_api.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import service_administration_api.entite.Branche;

public interface BrancheRepository extends JpaRepository<Branche, Short> {

    @Query("SELECT b FROM Branche b ORDER BY b.codebran")
    List<Branche> findAllOrdered();
}
