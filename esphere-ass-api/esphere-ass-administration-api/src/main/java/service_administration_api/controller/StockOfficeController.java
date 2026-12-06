package service_administration_api.controller;

import java.security.Principal;
import java.util.Objects;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import service_administration_api.DTO.ApiResponse;
import service_administration_api.entite.pooltpv.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.service.*;

@RestController @RequestMapping("/stock/current")
public class StockOfficeController {
    private final Infos_AdministrateurAgencePayLoadRepository agents;
    private final StockAttestationRepository stocks;
    private final StockSyncService sync;
    private final AsacOfficeStockClient client;
    public StockOfficeController(Infos_AdministrateurAgencePayLoadRepository agents,StockAttestationRepository stocks,StockSyncService sync,AsacOfficeStockClient client) {
        this.agents=agents;this.stocks=stocks;this.sync=sync;this.client=client;
    }
    private Infos_AdministrateurAgencePayLoad actor(String username,Principal principal) {
        if(principal==null) throw new AccessDeniedException("STOCK_CHECK.FORBIDDEN");
        return agents.findByUsername(username).filter(a->a.getLogin()!=null && a.getLogin().equalsIgnoreCase(principal.getName())
                && a.getOffice_code()!=null && !a.getOffice_code().isBlank())
            .orElseThrow(()->new AccessDeniedException("STOCK_CHECK.FORBIDDEN"));
    }
    public record Control(String officeCode,String officeName,boolean verified,Integer remaining,Integer delivered,Integer used,
                          int threshold,int critical,String status,String reasonKey) {}
    private Control local(Infos_AdministrateurAgencePayLoad agent,boolean verified,String reason) {
        var stock=CimaStockPolicy.select(stocks.findByOfficeCode(agent.getOffice_code())).orElse(null);
        int threshold=stock!=null && stock.getSeuilAlerte()!=null?stock.getSeuilAlerte():50;
        int critical=stock!=null && stock.getSeuilCritique()!=null?stock.getSeuilCritique():10;
        return new Control(agent.getOffice_code(),stock!=null?stock.getOfficeName():agent.getLibelleAgence(),verified,
            stock!=null?stock.getQuantiteDisponible():null,stock!=null?stock.getQuantiteTotaleApprovisionnee():null,
            stock!=null?stock.getQuantiteTotalConsommee():null,threshold,critical,
            verified && stock!=null?CimaStockPolicy.status(stock.getQuantiteDisponible(),threshold,critical):"UNKNOWN",reason);
    }
    @GetMapping("/status")
    public ApiResponse<Control> status(@RequestParam String username,Principal principal) {
        var agent=actor(username,principal);
        var local=local(agent,false,null);
        try {
            var remote=client.fetch(agent.getOffice_code(),agent.getUsername());
            return ApiResponse.success("OK",new Control(remote.officeCode(),remote.officeName(),true,remote.remaining(),remote.delivered(),remote.used(),
                local.threshold(),local.critical(),CimaStockPolicy.status(remote.remaining(),local.threshold(),local.critical()),null));
        } catch(Exception e) {return ApiResponse.success("OK",local(agent,false,reason(e.getMessage())));}
    }
    @PostMapping("/refresh")
    public ApiResponse<Control> refresh(@RequestParam String username,Principal principal) {
        var agent=actor(username,principal);
        var result=sync.syncBureau(agent.getOffice_code(),agent.getUsername());
        return ApiResponse.success("OK",local(agent,result.errors()==0,result.errors()==0?null:reason(result.errorMessage())));
    }
    private String reason(String reason) {return reason!=null && reason.startsWith("STOCK_CHECK.")?reason:"STOCK_CHECK.UNAVAILABLE";}
}
