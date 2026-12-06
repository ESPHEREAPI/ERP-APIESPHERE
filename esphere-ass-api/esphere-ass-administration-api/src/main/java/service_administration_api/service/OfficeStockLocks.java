package service_administration_api.service;
import java.util.concurrent.*;
import java.util.function.Supplier;
/** Serializes ASAC issuance and reconciliation for the same office in this application. */
public final class OfficeStockLocks {
    private static final ConcurrentMap<String,Object> LOCKS=new ConcurrentHashMap<>();
    private OfficeStockLocks() {}
    public static <T> T within(String office,Supplier<T> action) {
        synchronized(LOCKS.computeIfAbsent(office,key->new Object())) {return action.get();}
    }
}
