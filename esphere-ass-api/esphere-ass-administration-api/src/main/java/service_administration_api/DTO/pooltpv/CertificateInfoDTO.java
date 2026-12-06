package service_administration_api.DTO.pooltpv;

public record CertificateInfoDTO(
    String reference,
    String policeNumber,
    String licencePlate,
    String chassisNumber,
    String insuredName,
    String insuredPhone,
    String certTypeName,
    String certVariantName,
    String startsAt,
    String endsAt,
    String stateName,
    String stateLabel,
    String officeCode,
    String officeName,
    String producerCode,
    String producerName
) {
    public static CertificateInfoDTO from(service_administration_api.entite.pooltpv.CertificatePlayLoad cert) {
        var production = cert.getProduction();
        String officeName = production != null && cert.getOfficeCode() != null
                && cert.getOfficeCode().equals(production.getOfficeCode()) ? production.getOfficeName() : null;
        String producerName = cert.getUserName();
        if ((producerName == null || producerName.isBlank()) && (cert.getUserCode() == null || cert.getUserCode().isBlank())
                && production != null) producerName = production.getUserName();
        return new CertificateInfoDTO(cert.getReference(), cert.getPoliceNumber(), cert.getLicencePlate(),
                cert.getChassisNumber(), cert.getInsuredName(), cert.getInsuredPhone(), cert.getCertTypeName(),
                cert.getCertVariantName(), cert.getStartsAt(), cert.getEndsAt(), cert.getStateName(),
                cert.getStateLabel(), cert.getOfficeCode(), officeName, cert.getUserCode(), producerName);
    }
}
