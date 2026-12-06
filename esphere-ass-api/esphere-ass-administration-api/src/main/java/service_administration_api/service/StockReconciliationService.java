package service_administration_api.service;

import java.time.OffsetDateTime;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import service_administration_api.DTO.stock.OfficeStockSnapshot;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.enums.TypeMouvement;
import service_administration_api.repository.poolTPV.*;

@Service
public class StockReconciliationService {
    private final StockAttestationRepository stocks;
    private final MouvementStockRepository movements;
    public StockReconciliationService(StockAttestationRepository stocks,MouvementStockRepository movements) {this.stocks=stocks;this.movements=movements;}
    @Transactional
    public boolean apply(OfficeStockSnapshot remote, Long expectedId, OffsetDateTime expectedUpdate) {
        var current=CimaStockPolicy.select(stocks.lockCimaByOffice(remote.officeCode()));
        if(current.isPresent() && (!Objects.equals(current.get().getId(),expectedId)
                || !Objects.equals(current.get().getUpdatedAt(),expectedUpdate))) throw new IllegalStateException("STOCK_CHECK.BUSY");
        if(current.isEmpty() && expectedId!=null) throw new IllegalStateException("STOCK_CHECK.BUSY");
        var stock=current.orElseGet(StockAttestation::new);
        if(stock.getQuantiteReservee()!=null && stock.getQuantiteReservee()>0) throw new IllegalStateException("STOCK_CHECK.BUSY");
        boolean created=current.isEmpty();
        int before=stock.getQuantiteDisponible()==null?0:stock.getQuantiteDisponible();
        stock.setOfficeCode(remote.officeCode());stock.setOfficeName(remote.officeName());stock.setOrgCode(remote.organizationCode());
        stock.setCertTypeCode("cima");stock.setCertTypeName("CIMA");
        stock.setQuantiteDisponible(remote.remaining());stock.setQuantiteTotaleApprovisionnee(remote.delivered());stock.setQuantiteTotalConsommee(remote.used());
        if(created) {stock.setCreatedAt(remote.checkedAt());stock.setCreatedBy("SYSTEM-SYNC");}
        stock.setUpdatedAt(remote.checkedAt());stock.recalculerStatut();stocks.saveAndFlush(stock);
        if(before!=remote.remaining()) {
            var move=new MouvementStock();move.setStockAttestation(stock);move.setOfficeCode(remote.officeCode());move.setCertTypeCode("cima");
            move.setTypeMouvement(remote.remaining()>before?TypeMouvement.AJUSTEMENT_PLUS:TypeMouvement.AJUSTEMENT_MOINS);
            move.setQuantite(Math.abs(remote.remaining()-before));move.setQuantiteAvant(before);move.setQuantiteApres(remote.remaining());
            move.setReferenceSource("ASAC-STOCK");move.setMotif("ASAC: delivered="+remote.delivered()+", used="+remote.used()+", remaining="+remote.remaining());
            move.setCreatedAt(remote.checkedAt());move.setCreatedBy("SYSTEM-SYNC");movements.save(move);
        }
        return created;
    }
}
