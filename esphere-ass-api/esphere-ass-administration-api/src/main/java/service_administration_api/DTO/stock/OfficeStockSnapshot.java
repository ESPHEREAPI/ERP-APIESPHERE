package service_administration_api.DTO.stock;
import java.time.OffsetDateTime;
public record OfficeStockSnapshot(String officeCode,String officeName,String organizationCode,
    int delivered,int used,int remaining,OffsetDateTime checkedAt) {}
