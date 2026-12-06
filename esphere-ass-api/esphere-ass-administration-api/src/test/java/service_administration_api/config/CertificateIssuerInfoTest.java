package service_administration_api.config;

import org.junit.jupiter.api.Test;
import service_administration_api.DTO.pooltpv.CertificateInfoDTO;
import service_administration_api.entite.pooltpv.CertificatePlayLoad;
import service_administration_api.entite.pooltpv.ProductionPayload;
import static org.junit.jupiter.api.Assertions.*;

class CertificateIssuerInfoTest {
    @Test void issuerComesFromTheRecordedCertificateAndMatchingProductionOffice() {
        var certificate = new CertificatePlayLoad();
        certificate.setOfficeCode("ISSUING-OFFICE"); certificate.setUserCode("ISSUING-USER"); certificate.setUserName("Original producer");
        var production = new ProductionPayload(); production.setOfficeCode("ISSUING-OFFICE");
        production.setOfficeName("Original office"); production.setUserName("Other producer"); certificate.setProduction(production);
        var dto = CertificateInfoDTO.from(certificate);
        assertEquals("ISSUING-OFFICE", dto.officeCode()); assertEquals("Original office", dto.officeName());
        assertEquals("ISSUING-USER", dto.producerCode()); assertEquals("Original producer", dto.producerName());
    }
    @Test void missingMetadataStaysUnknownAndNeverUsesAnUnrelatedOfficeOrProducer() {
        var certificate = new CertificatePlayLoad(); certificate.setOfficeCode("ISSUER"); certificate.setUserCode("KNOWN-USER");
        var production = new ProductionPayload(); production.setOfficeCode("OTHER");
        production.setOfficeName("Unrelated office"); production.setUserName("Unrelated producer"); certificate.setProduction(production);
        var dto = CertificateInfoDTO.from(certificate);
        assertNull(dto.officeName()); assertNull(dto.producerName()); assertEquals("KNOWN-USER", dto.producerCode());
        certificate.setProduction(null); assertNull(CertificateInfoDTO.from(certificate).officeName());
    }
}
