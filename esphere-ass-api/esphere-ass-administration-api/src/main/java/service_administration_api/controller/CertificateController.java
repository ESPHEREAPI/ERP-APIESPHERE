/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.controller;

import jakarta.validation.Valid;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import service_administration_api.DTO.pooltpv.ActionResponse;
import service_administration_api.DTO.pooltpv.CertificateInfoDTO;
import service_administration_api.DTO.pooltpv.MotifActionDTO;
import service_administration_api.DTO.pooltpv.SuspendCancelRequest;
import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.ProductionPayloadResponse;
import service_administration_api.DTO.pooltpv.HistoriqueActionDTO;
import service_administration_api.entite.pooltpv.HistoriqueAction;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import service_administration_api.entite.pooltpv.StockAttestation;
import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
import service_administration_api.repository.poolTPV.StockAttestationRepository;
import service_administration_api.service.CertificateService;
import service_administration_api.service.StockSyncService;

/**
 *
 * @author USER01
 */
@RestController
@RequestMapping("/certificates")
// Autorise Angular (localhost:4200) à appeler ce backend
//@CrossOrigin(origins = "http://localhost:4200")
public class CertificateController {

    private final CertificateService service;
    private final Infos_AdministrateurAgencePayLoadRepository agentRepository;
    private final StockAttestationRepository stockRepository;
    private final StockSyncService stockSyncService;
    private final ObjectMapper objectMapper;

    public CertificateController(CertificateService service,
            Infos_AdministrateurAgencePayLoadRepository agentRepository,
            StockAttestationRepository stockRepository,
            StockSyncService stockSyncService, ObjectMapper objectMapper) {
        this.service = service;
        this.agentRepository = agentRepository;
        this.stockRepository = stockRepository;
        this.stockSyncService = stockSyncService;
        this.objectMapper = objectMapper;
    }

    // ════════════════════════════════════════════════════════════════
    // ENDPOINT 1 : POST /api/v1/certificates/{username}
    // ════════════════════════════════════════════════════════════════
    @PostMapping("/trailer-rc/quote")
    public ResponseEntity<service_administration_api.service.TrailerRcCalculator.Quote> quoteTrailerRc(
            @RequestBody service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest production) {
        return ResponseEntity.ok(service.quoteTrailerRc(production));
    }

    @PostMapping("/prepare")
    public ResponseEntity<InsuranceCertificateRequest> prepareCertificate(@RequestBody @Valid InsuranceCertificateRequest request) {
        return ResponseEntity.ok(service.prepareCertificateRequest(request));
    }

    @PostMapping("/{username}")
    public ResponseEntity<ProductionPayloadResponse> createCertificate(
            @PathVariable String username,
            @RequestBody @Valid InsuranceCertificateRequest request) {

        // ── 1. Identification du bureau de l'utilisateur connecté ────
        Infos_AdministrateurAgencePayLoad agent = agentRepository.findByUsername(username)
                .orElse(null);
        if (agent == null) {
            return stockError(HttpStatus.UNAUTHORIZED, "STOCK.UNKNOWN_USER");
        }
        String officeCode = agent.getOffice_code();
        if(officeCode==null || !officeCode.equals(request.office_code()))
            return stockError(HttpStatus.FORBIDDEN,"STOCK_CHECK.WRONG_OFFICE");
        return service_administration_api.service.OfficeStockLocks.within(officeCode,()->createForOffice(username,officeCode,request));
    }

    private ResponseEntity<ProductionPayloadResponse> createForOffice(String username,String officeCode,InsuranceCertificateRequest request) {
        service.validateTrailerRc(request);

        int quantiteDemandee = request.productions().stream()
                .mapToInt(production -> Boolean.TRUE.equals(production.vehicleHasTrailer()) ? 2 : 1).sum();
        List<StockAttestation> stocks = stockRepository.findByOfficeCode(officeCode);
        boolean verified=false;
        for (int tentative=0; tentative<2; tentative++) {
            var result=stockSyncService.syncBureau(officeCode,username);
            verified=result!=null && result.errors()==0;
            stocks=stockRepository.findByOfficeCode(officeCode);
            if(verified && stockSuffisant(stocks,quantiteDemandee)) break;
        }
        if(!verified) return stockError(HttpStatus.SERVICE_UNAVAILABLE,"STOCK_CHECK.UNAVAILABLE");
        if(!stockSuffisant(stocks,quantiteDemandee)) return stockError(HttpStatus.UNPROCESSABLE_ENTITY,
            stocks.isEmpty()?"STOCK.NOT_INIT":"STOCK.INSUFFICIENT");

        // ── Production (tous les contrôles sont passés) ──────────────
        System.out.println(request);
        ProductionPayloadResponse response = service.sendAndSave(request, username);
        System.out.println("service_administration_api.controller.CertificateController.createCertificate() :"+response);

        return ResponseEntity
                .status(response.status())
                .body(response);
    }

    private boolean stockSuffisant(List<StockAttestation> stocks, int quantiteDemandee) {
        return service_administration_api.service.CimaStockPolicy.select(stocks)
                .map(stock -> stock.getQuantiteDisponible()!=null && stock.getQuantiteDisponible()>=quantiteDemandee).orElse(false);
    }

    /**
     * Réponse d'erreur stock — même structure que la réponse succès.
     * Le message contient la clé i18n ; data est null.
     * Exemple : {"status": 422, "message": "STOCK.NOT_INIT", "data": null}
     */
    private ResponseEntity<ProductionPayloadResponse> stockError(HttpStatus status, String messageKey) {
        return ResponseEntity.status(status)
                .body(new ProductionPayloadResponse(status.value(), messageKey, null));
    }

    // ════════════════════════════════════════════════════════════════
    // ENDPOINT 2 : GET /api/v1/certificates
    // ════════════════════════════════════════════════════════════════
    /**
     * Récupère toutes les productions sauvegardées en Oracle
     *
     * Utilisé par Angular pour afficher la liste
     *
     * @return Liste de toutes les ApiResponse en base
     */
    @GetMapping("/all/{codeagence}")
    public ResponseEntity<List<ProductionPayloadResponse>> getAllProductions(@PathVariable String codeagence) {

        List<ProductionPayloadResponse> productions = service.getAllProductions(codeagence);

        // 200 OK + liste JSON
        return ResponseEntity.ok(productions);
    }

    // ════════════════════════════════════════════════════════════════
    // ENDPOINT 3 : GET /api/v1/certificates/{id}
    // ════════════════════════════════════════════════════════════════
    /**
     * Récupère une production par son ID Oracle
     *
     * @param id L'ID Oracle de la production (Long)
     * @return La production correspondante
     */
    @GetMapping("/{id}")
    public ResponseEntity<ProductionPayloadResponse> getById(
            // @PathVariable extrait {id} depuis l'URL
            @PathVariable Long id) {

        ProductionPayloadResponse response = service.getById(id);
        return ResponseEntity.ok(response);
    }

    // ════════════════════════════════════════════════════════════════
    // ENDPOINT 4 : GET /api/v1/certificates/{id}/download
    // ════════════════════════════════════════════════════════════════
    /**
     * Streame le PDF d'un certificat stocké en Oracle (BLOB) vers Angular ou le
     * navigateur directement
     *
     * @param id L'ID Oracle du certificat
     * @return Les bytes du PDF avec Content-Type application/pdf
     */
    @GetMapping("/ref/{reference}/download")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable String reference) {

        // Récupère les bytes du PDF depuis Oracle BLOB
         
        byte[] pdfBytes = service.getPdfBytes(reference);

        HttpHeaders headers = new HttpHeaders();

        // Indique au navigateur que c'est un fichier PDF
        String type = pdfBytes.length > 3 && pdfBytes[0] == '%' && pdfBytes[1] == 'P'
                ? "application/pdf" : pdfBytes.length > 2 && (pdfBytes[0] & 0xff) == 0x89
                ? "image/png" : "image/jpeg";
        headers.setContentType(MediaType.parseMediaType(type));

        // "inline"     → affiche dans le navigateur
        // "attachment" → force le téléchargement
        headers.setContentDisposition(org.springframework.http.ContentDisposition.inline().build());

        headers.setContentLength(pdfBytes.length);

        return ResponseEntity
                .ok()
                .headers(headers)
                .body(pdfBytes);
    }
    
    @GetMapping("/ref/{reference}/archive")
public ResponseEntity<byte[]> downloadProductionArchive(
        @PathVariable String reference // cette reference doit etre celui de la production
) {
    byte[] archiveBytes =
        service.getProductionArchiveBytes(reference);

    HttpHeaders headers = new HttpHeaders();

    headers.setContentType(
        MediaType.parseMediaType("application/zip")
    );

    headers.setContentDisposition(
        ContentDisposition
            .attachment()
            .filename("production-" + reference + ".zip")
            .build()
    );

    headers.setContentLength(archiveBytes.length);

    return ResponseEntity
        .ok()
        .headers(headers)
        .body(archiveBytes);
}
    
     @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable Long id) {

        // Récupère les bytes du PDF depuis Oracle BLOB
         
        byte[] pdfBytes = service.getPdfBytes(id);

        HttpHeaders headers = new HttpHeaders();

        // Indique au navigateur que c'est un fichier PDF
        headers.setContentType(MediaType.APPLICATION_PDF);

        // "inline"     → affiche dans le navigateur
        // "attachment" → force le téléchargement
        headers.setContentDispositionFormData("inline",
                "certificat- id" + id + ".pdf");

        headers.setContentLength(pdfBytes.length);

        return ResponseEntity
                .ok()
                .headers(headers)
                .body(pdfBytes);
    }

    // ════════════════════════════════════════════════════════════════
    // INFO CERTIFICAT : GET /certificates/info/{reference}
    // ════════════════════════════════════════════════════════════════
    @GetMapping("/info/{reference}")
    public ResponseEntity<CertificateInfoDTO> getCertificateInfo(@PathVariable String reference) {
        return ResponseEntity.ok(service.getCertificateInfo(reference));
    }

    // ════════════════════════════════════════════════════════════════
    // FLOTTE : GET /certificates/fleet/{policeNumber}
    // Retourne tous les certificats d'une police (flotte)
    // ════════════════════════════════════════════════════════════════
    @GetMapping("/fleet/{policeNumber}")
    public ResponseEntity<List<CertificateInfoDTO>> getFleet(@PathVariable String policeNumber) {
        return ResponseEntity.ok(service.getCertificatesByPolice(policeNumber));
    }

    // ════════════════════════════════════════════════════════════════
    // RECHERCHE FLEXIBLE : GET /certificates/search?type=REFERENCE|POLICE|PLATE&value=...&plate=...
    // ════════════════════════════════════════════════════════════════
    @GetMapping("/search")
    public ResponseEntity<CertificateInfoDTO> searchCertificate(
            @RequestParam(defaultValue = "REFERENCE") String type,
            @RequestParam String value,
            @RequestParam(required = false) String plate) {
        return ResponseEntity.ok(service.getCertificateInfoBySearch(type, value, plate));
    }

    // ════════════════════════════════════════════════════════════════
    // MOTIFS PAR TYPE : GET /certificates/motifs/{typeAction}
    // ════════════════════════════════════════════════════════════════
    @GetMapping("/motifs/{typeAction}")
    public ResponseEntity<List<MotifActionDTO>> getMotifs(@PathVariable String typeAction) {
        return ResponseEntity.ok(service.getMotifsByType(typeAction));
    }

    // ════════════════════════════════════════════════════════════════
    // SUSPENSION : POST /certificates/{reference}/suspend?username=...
    // ════════════════════════════════════════════════════════════════
    @PostMapping("/{reference}/suspend")
    public ResponseEntity<ActionResponse> suspend(
            @PathVariable String reference,
            @RequestParam String username,
            @RequestBody @Valid SuspendCancelRequest req) {
        ActionResponse resp = service.suspendCertificate(reference, req, username);
        return ResponseEntity.ok(resp);
    }

    // ════════════════════════════════════════════════════════════════
    // ANNULATION : POST /certificates/{reference}/cancel?username=...
    // ════════════════════════════════════════════════════════════════
    @PostMapping("/{reference}/cancel")
    public ResponseEntity<ActionResponse> cancel(
            @PathVariable String reference,
            @RequestParam String username,
            @RequestBody @Valid SuspendCancelRequest req) {
        ActionResponse resp = service.cancelCertificate(reference, req, username);
        return ResponseEntity.ok(resp);
    }

    // ════════════════════════════════════════════════════════════════
    // RESILIATION : POST /certificates/{reference}/resiliation?username=...
    // ════════════════════════════════════════════════════════════════
    @PostMapping("/{reference}/resiliation")
    public ResponseEntity<ActionResponse> resiliation(
            @PathVariable String reference,
            @RequestParam String username,
            @RequestBody @Valid SuspendCancelRequest req) {
        ActionResponse resp = service.resiliationCertificate(reference, req, username);
        return ResponseEntity.ok(resp);
    }

    // ════════════════════════════════════════════════════════════════
    // HISTORIQUE : GET /certificates/{reference}/historique
    //              GET /certificates/historique/office/{officeCode}
    //              GET /certificates/historique/office/{officeCode}/{typeAction}
    // ════════════════════════════════════════════════════════════════
    @GetMapping("/{reference}/historique")
    public ResponseEntity<List<HistoriqueActionDTO>> historiqueRef(@PathVariable String reference) {
        return ResponseEntity.ok(service.getHistoriqueByReference(reference));
    }

    @GetMapping("/historique/office/{officeCode}")
    public ResponseEntity<List<HistoriqueActionDTO>> historiqueOffice(@PathVariable String officeCode) {
        return ResponseEntity.ok(service.getHistoriqueByOffice(officeCode));
    }

    @GetMapping("/historique/office/{officeCode}/{typeAction}")
    public ResponseEntity<List<HistoriqueActionDTO>> historiqueOfficeType(
            @PathVariable String officeCode,
            @PathVariable String typeAction) {
        return ResponseEntity.ok(service.getHistoriqueByOfficeAndType(officeCode, typeAction));
    }

    /**
     * GET /api/v1/police/check?number=POL-2026-00123
     *
     * Appelé automatiquement par Angular quand l'utilisateur termine la saisie
     * du numéro de police (debounce 600ms)
     *
     * Réponse si trouvée : { exists: true, ...tous les champs } Réponse si
     * absente : { exists: false, policeNumber: "..." }
     */
    @GetMapping("/check")
    public ResponseEntity<JsonNode> checkPolice(
            @RequestParam("police") String policeNumber, @RequestParam("username") String username) {

        if (policeNumber == null || policeNumber.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        InsuranceCertificateRequest response
                = service.checkPolice(policeNumber.trim(),username.trim());


        // Compatibilite du formulaire existant : seule cette reponse expose vignette.
        // Le DTO de production conserve dta pour tous les appels a ASAC.
        ObjectNode formResponse = objectMapper.valueToTree(response);
        for (JsonNode production : formResponse.path("productions")) {
            if (production instanceof ObjectNode fields) {
                JsonNode dta = fields.remove("dta");
                if (dta != null) fields.set("vignette", dta);
            }
        }
        return ResponseEntity.ok(formResponse);
    }
}
