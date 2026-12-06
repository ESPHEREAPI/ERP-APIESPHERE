package service_administration_api.service;

import java.util.*;
import service_administration_api.entite.pooltpv.StockAttestation;

public final class CimaStockPolicy {
    private CimaStockPolicy() {}
    public static Optional<StockAttestation> select(List<StockAttestation> stocks) {
        var cima=stocks.stream().filter(s -> "cima".equalsIgnoreCase(Objects.toString(s.getCertTypeCode(), "").trim())
            && (s.getCertVariantCode()==null || s.getCertVariantCode().isBlank())).toList();
        if(cima.size()>1) throw new IllegalStateException("STOCK_CHECK.AMBIGUOUS");
        return cima.stream().findFirst();
    }
    public static String status(int remaining, int alert, int critical) {
        return remaining<=0 ? "RUPTURE" : remaining<=critical ? "CRITIQUE" : remaining<=alert ? "ALERTE" : "NORMAL";
    }
}
