package service_administration_api.service;

import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.*;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.repository.poolTPV.*;

@Service @Slf4j
public class StockSyncService {
    private final Infos_AdministrateurAgencePayLoadRepository agents;
    private final StockAttestationRepository stocks;
    private final AsacOfficeStockClient client;
    private final StockReconciliationService reconciliation;
    private volatile StockSyncResult lastResult;
    public StockSyncService(Infos_AdministrateurAgencePayLoadRepository agents,StockAttestationRepository stocks,
            AsacOfficeStockClient client,StockReconciliationService reconciliation) {
        this.agents=agents;this.stocks=stocks;this.client=client;this.reconciliation=reconciliation;
    }
    @Scheduled(cron="${stock.sync.cron:0 0 * * * *}")
    public void syncScheduled() {lastResult=syncNow();log.info("[STOCK-SYNC] Scheduled result: {}",lastResult);}
    public StockSyncResult syncNow() {
        // Try each account belonging to the office until one is permitted by ASAC.
        var offices=new LinkedHashMap<String,List<Infos_AdministrateurAgencePayLoad>>();
        for(var agent:agents.findAll()) if(agent.getOffice_code()!=null && !agent.getOffice_code().isBlank())
            offices.computeIfAbsent(agent.getOffice_code(),key->new ArrayList<>()).add(agent);
        int created=0,updated=0,errors=0;String reason=null;
        for(var entry:offices.entrySet()) {
            boolean success=false;
            for(var agent:entry.getValue()) {
                var result=syncBureau(entry.getKey(),agent.getUsername());
                if(result.errors()==0) {created+=result.created();updated+=result.updated();success=true;break;}
                reason=result.errorMessage();
            }
            if(!success) {errors++;log.warn("[STOCK-SYNC] Office {} unchanged: {}",entry.getKey(),reason);}
        }
        return lastResult=new StockSyncResult(created,updated,0,errors,errors==0?null:reason);
    }
    public StockSyncResult syncBureau(String office,String username) {
        if(office==null || username==null) return new StockSyncResult(0,0,0,1,"STOCK_CHECK.FORBIDDEN");
        return OfficeStockLocks.within(office,()->syncOffice(office,username));
    }
    private StockSyncResult syncOffice(String office,String username) {
        try {
            var agent=agents.findByUsername(username).filter(a->Objects.equals(office,a.getOffice_code()));
            if(agent.isEmpty()) return new StockSyncResult(0,0,0,1,"STOCK_CHECK.FORBIDDEN");
            var before=CimaStockPolicy.select(stocks.findByOfficeCode(office));
            Long id=before.map(s->s.getId()).orElse(null);
            var updated=before.map(s->s.getUpdatedAt()).orElse(null);
            var snapshot=client.fetch(office,username);
            boolean created=reconciliation.apply(snapshot,id,updated);
            return new StockSyncResult(created?1:0,created?0:1,0,0,null);
        } catch(Exception e) {
            String reason=e.getMessage()!=null && e.getMessage().startsWith("STOCK_CHECK.")?e.getMessage():"STOCK_CHECK.UNAVAILABLE";
            log.warn("[STOCK-SYNC] Office {} unchanged: {}",office,reason);
            return new StockSyncResult(0,0,0,1,reason);
        }
    }
    @Async
    public void syncBureauSiNonInitialise(String office,String username) {syncBureau(office,username);}
    public StockSyncResult getLastResult(){return lastResult;}
    public record StockSyncResult(int created,int updated,int skipped,int errors,String errorMessage) {}
}
