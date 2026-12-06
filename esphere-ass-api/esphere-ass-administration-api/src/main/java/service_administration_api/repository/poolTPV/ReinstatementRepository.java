package service_administration_api.repository.poolTPV;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import service_administration_api.entite.pooltpv.ReinstatementRecord;
public interface ReinstatementRepository extends JpaRepository<ReinstatementRecord,Long> {
    Optional<ReinstatementRecord> findBySourceReference(String reference);
    Optional<ReinstatementRecord> findByNewReference(String reference);
}
