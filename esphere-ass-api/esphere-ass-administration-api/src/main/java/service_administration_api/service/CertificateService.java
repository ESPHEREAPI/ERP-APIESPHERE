package service_administration_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.*;
import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.ProductionPayloadResponse;
import service_administration_api.DTO.pooltpv.SuspendCancelRequest;
import service_administration_api.DTO.pooltpv.ActionResponse;
import service_administration_api.DTO.pooltpv.MotifActionDTO;
import service_administration_api.DTO.pooltpv.CertificateInfoDTO;
import service_administration_api.DTO.pooltpv.HistoriqueActionDTO;
import service_administration_api.entite.pooltpv.CertificatePlayLoad;
import service_administration_api.entite.pooltpv.ProductionPayload;
import service_administration_api.entite.pooltpv.HistoriqueAction;
import service_administration_api.entite.pooltpv.MotifAction;
import service_administration_api.entite.ZenAttdigAsac;
import service_administration_api.exception.*;
import service_administration_api.mapper.*;
import service_administration_api.repository.*;
import service_administration_api.repository.poolTPV.*;
import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
import org.springframework.context.annotation.Lazy;
import java.net.URI;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;

@Service
@Slf4j
public class CertificateService {  // ← @Transactional retiré du niveau classe

    private final RcAuditService rcAudit;
    private final RestTemplate restTemplate;
    private final ProductionPayloadRepository productionRepository;
    private final CertificateRepository certificateRepository;
    private final ZenAttdigAsacRepository zenAttdigAsacRepository;
    private final ZenAttdigAsacSearchRepository policeSearchRepository;
    private final AttestationRisqueRepository attestationRisqueRepository;
    private final NatureDocumentRepository natureDocumentRepository;
    private final Infos_AdministrateurAgencePayLoadRepository administrateurAgencePayLoadRepository;
    private final ProductionMapper mapper;
    private final ObjectMapper objectMapper;
    private final CategorieVehiculeRepository categorieVehiculeRepository;
    private final EnergieVehiculeRepository energieVehiculeRepository;
    private final GenreVehiculeRepository genreVehiculeRepository;
    private final ProfessionAssureRepository professionAssureRepository;
    private final TypeAssureRepository typeAssureRepository;
    private final TypeVehiculeRepository typeVehiculeRepository;
    private final UsageVehiculeRepository usageVehiculeRepository;
    private final ZoneCirculationRepository zoneCirculationRepository;
    private final StockAttestationService stockService;
    private final MotifActionRepository motifActionRepository;
    private final HistoriqueActionRepository historiqueActionRepository;
    

    @Value("${api.external.url.production}")
    private String externalApiUrl;

    @Value("${api.external.url.suspend}")
    private String suspendApiUrl;

    @Value("${api.external.url.reinstate}")
    private String reinstateApiUrl;

    @Value("${api.external.url.cancel}")
    private String cancelApiUrl;

    @Value("${api.external.token}")
    private String apiTokenUrl;
    @Value("${api.X-App-Id}")
    private String xAppId;

    // Volatile pour la visibilité en environnement multi-thread
    private volatile String token_final = null;
    // Username pour lequel token_final a été obtenu — évite qu'un utilisateur
    // réutilise le token (et donc l'office/point de vente) d'un autre utilisateur.
    private volatile String tokenOwnerUsername = null;

    public CertificateService(RestTemplate restTemplate,
            ProductionPayloadRepository productionRepository,
            CertificateRepository certificateRepository,
            ProductionMapper mapper,
            ObjectMapper objectMapper,
            ZenAttdigAsacRepository zenAttdigAsacRepository,
            ZenAttdigAsacSearchRepository policeSearchRepository,
            AttestationRisqueRepository attestationRisqueRepository,
            NatureDocumentRepository natureDocumentRepository,
            Infos_AdministrateurAgencePayLoadRepository administrateurAgencePayLoadRepository,
            CategorieVehiculeRepository categorieVehiculeRepository,
            EnergieVehiculeRepository energieVehiculeRepository,
            TypeAssureRepository typeAssureRepository,
            TypeVehiculeRepository typeVehiculeRepository,
            UsageVehiculeRepository usageVehiculeRepository,
            ZoneCirculationRepository zoneCirculationRepository,
            ProfessionAssureRepository professionAssureRepository,
            GenreVehiculeRepository genreVehiculeRepository,
            @Lazy StockAttestationService stockService,
            MotifActionRepository motifActionRepository,
            HistoriqueActionRepository historiqueActionRepository, RcAuditService rcAudit) {
        this.rcAudit=rcAudit;
        this.restTemplate = restTemplate;
        this.productionRepository = productionRepository;
        this.certificateRepository = certificateRepository;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.zenAttdigAsacRepository = zenAttdigAsacRepository;
        this.policeSearchRepository = policeSearchRepository;
        this.attestationRisqueRepository = attestationRisqueRepository;
        this.natureDocumentRepository = natureDocumentRepository;
        this.administrateurAgencePayLoadRepository = administrateurAgencePayLoadRepository;
        this.energieVehiculeRepository = energieVehiculeRepository;
        this.genreVehiculeRepository = genreVehiculeRepository;
        this.professionAssureRepository = professionAssureRepository;
        this.typeAssureRepository = typeAssureRepository;
        this.typeVehiculeRepository = typeVehiculeRepository;
        this.usageVehiculeRepository = usageVehiculeRepository;
        this.zoneCirculationRepository = zoneCirculationRepository;
        this.categorieVehiculeRepository = categorieVehiculeRepository;
        this.stockService = stockService;
        this.motifActionRepository = motifActionRepository;
        this.historiqueActionRepository = historiqueActionRepository;
    }

    // ════════════════════════════════════════════════════════════════
    // LOGIN
    // ════════════════════════════════════════════════════════════════
    public String JwtLoginCertificate(String username) throws Exception {
        Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundException(
                "Utilisateur introuvable, veuillez contacter votre administrateur"));

        LoginCertificatRequest loginRequest = new LoginCertificatRequest(infos.getUsername());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-App-Id", xAppId);

        HttpEntity<LoginCertificatRequest> entity = new HttpEntity<>(loginRequest, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    apiTokenUrl, HttpMethod.POST, entity, String.class);

            log.info("Login ASAC réussi pour [{}]", infos.getUsername());
            String authenticatedToken = objectMapper.readTree(response.getBody()).get("token").asText();
            this.token_final = authenticatedToken;
            this.tokenOwnerUsername = username;
            return authenticatedToken;
        } catch (HttpClientErrorException | HttpServerErrorException ex) {
            log.error("Échec du login ASAC [{}] : {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new ExternalApiPayloadException(
                    ex.getStatusCode().value(),
                    new ApiErrorPayloadResponse(
                            "Échec d'authentification auprès de l'API externe",
                            java.util.Map.of("login", List.of(ex.getResponseBodyAsString()))
                    )
            );
        }
    }

    // ════════════════════════════════════════════════════════════════
    // TOKEN — accès partagé pour les services qui ont besoin du token PoolTPV
    // ════════════════════════════════════════════════════════════════
    /**
     * Retourne le token PoolTPV courant, en déclenchant un login si nécessaire.
     * Utilisé par StockAuditService pour appeler /statistics/usage. Retourne
     * null si le login échoue (ne lève pas d'exception).
     */
    public String ensureTokenAndGet(String username) {
        if (token_final == null || !java.util.Objects.equals(username, tokenOwnerUsername)) {
            try {
                JwtLoginCertificate(username);
            } catch (Exception e) {
                log.warn("Impossible d'obtenir le token PoolTPV pour [{}] : {}", username, e.getMessage());
                return null;
            }
        }
        return token_final;
    }

    // ════════════════════════════════════════════════════════════════
    // MÉTHODE PRINCIPALE — POST /api/v1/certificates
    // ════════════════════════════════════════════════════════════════
    // Pas de @Transactional ici : l'appel API externe ne doit pas être dans
    // une transaction Spring — si l'ASAC répond 422, la transaction ne se
    // retrouve pas en état rollback-only, évitant l'UnexpectedRollbackException.
    public TrailerRcCalculator.Quote quoteTrailerRc(ProductionPayloadRequest production) {
        return new TrailerRcCalculator().calculate(production);
    }

    public void validateTrailerRc(InsuranceCertificateRequest request) {
        for (var production : request.productions()) {
            if (Boolean.TRUE.equals(production.vehicleHasTrailer())) {
                new TrailerRcCalculator().validate(production);
                new TrailerProductionPreparer(objectMapper).validateDetails(production);
            }
        }
    }

    public InsuranceCertificateRequest prepareCertificateRequest(InsuranceCertificateRequest request) {
        return new TrailerProductionPreparer(objectMapper).prepare(request);
    }

    public ProductionPayloadResponse sendAndSave(InsuranceCertificateRequest request, String username) {
        validateTrailerRc(request);

        // ── ÉTAPE 1 : Appel API externe (hors transaction) ───────────
        // Peut lever ExternalApiPayloadException (422, 401, etc.) → propagée directement
        var attempt=rcAudit.begin(request,username);
        ProductionPayloadResponse apiResponse;
        try { apiResponse = callExternalApi(prepareCertificateRequest(request), username); }
        catch(RuntimeException error) { rcAudit.rejected(attempt,error); throw error; }
        rcAudit.accepted(attempt,request,apiResponse);

        // ── ÉTAPES 2 & 3 : Sauvegarde en Oracle (dans sa propre transaction)
        return persistProduction(apiResponse, username);
    }

    @Transactional
    public ProductionPayloadResponse persistProduction(ProductionPayloadResponse apiResponse, String username) {

        // ── ÉTAPE 2 : Sauvegarde en Oracle ───────────────────────────
        ProductionPayload productionEntity = mapper.apiResponseToEntity(apiResponse.data());
        productionEntity.setAsacResponseJson(apiResponse.rawResponse());
        ProductionPayload savedProduction = productionRepository.save(productionEntity);

        // ── ÉTAPE 2b : Déduction automatique du stock ─────────────────
        deduireStockProduction(savedProduction, username);

        // ── ÉTAPE 3 : Téléchargement des PDFs ────────────────────────
        savedProduction.getCertificates().forEach(cert -> {
            if (cert.getChildDownloadLink() != null) {
                try {
                    cert.setChildDocumentBytes(downloadPdf(cert.getChildDownloadLink()));
                    certificateRepository.save(cert);
                } catch (Exception e) {
                    log.warn("Document enfant non archivé pour [{}] : {}", cert.getChildReference(), e.getMessage());
                }
            }
            try {
                byte[] pdfBytes = downloadPdf(cert.getDownloadLink());
                cert.setPdfBytes(pdfBytes);
                certificateRepository.save(cert);
            } catch (Exception e) {
                log.warn("Erreur téléchargement PDF pour [{}] : {}", cert.getReference(), e.getMessage());
            }
        });

        return apiResponse;
    }

    // ════════════════════════════════════════════════════════════════
    // GET ALL
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public List<ProductionPayloadResponse> getAllProductions(String codeagence) {
        return productionRepository.findByOfficeCodeAndReferenceIsNotNullOrderByCreatedAtDesc(codeagence)
                .stream()
                .map(mapper::entityToResponse)
                .toList();
    }

    // ════════════════════════════════════════════════════════════════
    // GET BY ID
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public ProductionPayloadResponse getById(Long id) {
        ProductionPayload entity = productionRepository.findById(id)
                .orElseThrow(() -> new CertificateNotFoundException(id));
        return mapper.entityToResponse(entity);
    }

    // ════════════════════════════════════════════════════════════════
    // DOWNLOAD PDF
    // ════════════════════════════════════════════════════════════════
    @Transactional
    public byte[] getPdfBytes(String reference) {
        CertificatePlayLoad cert = certificateRepository.findByReference(reference).orElse(null);
        boolean child = cert == null;
        if (child) {
            cert = certificateRepository.findByChildReference(reference)
                    .orElseThrow(() -> new CertificateNotFoundException(reference));
        }
        byte[] bytes = child ? cert.getChildDocumentBytes() : cert.getPdfBytes();
        if (bytes == null || bytes.length == 0) {
            bytes = downloadPdf(child ? cert.getChildDownloadLink() : cert.getDownloadLink());
            if (child) cert.setChildDocumentBytes(bytes);
            else cert.setPdfBytes(bytes);
            certificateRepository.save(cert);
        }
        return bytes;
    }

    @Transactional(readOnly = true)
    public byte[] getProductionArchiveBytes(
            String productionReference
    ) {
        if (productionReference == null
                || productionReference.isBlank()) {
            throw new IllegalArgumentException(
                    "La référence de production est obligatoire"
            );
        }

        ProductionPayload production = productionRepository
                .findFirstByReference(productionReference.trim())
                .orElseThrow(() -> new CertificateNotFoundException(
                "Production introuvable : " + productionReference
        ));

        String downloadLink = production.getDownloadLink();

        if (downloadLink == null || downloadLink.isBlank()) {
            throw new IllegalStateException(
                    "Aucun lien ZIP disponible pour la production : "
                    + productionReference
            );
        }

        return downloadProductionArchive(downloadLink);
    }

    @Transactional(readOnly = true)
    public byte[] getProductionArchiveBytes(
            ProductionPayload productionPayload
    ) {
        if (productionPayload == null
               ) {
            throw new IllegalArgumentException(
                    "La référence de production est obligatoire"
            );
        }

//        ProductionPayload production = productionRepository
//                .findFirstByReference(productionReference.trim())
//                .orElseThrow(() -> new CertificateNotFoundException(
//                "Production introuvable : " + productionReference
//        ));

        String downloadLink = productionPayload.getDownloadLink();

        if (downloadLink == null || downloadLink.isBlank()) {
            throw new IllegalStateException(
                    "Aucun lien ZIP disponible pour la production : "
                    + productionPayload.getReference()
            );
        }

        return downloadProductionArchive(downloadLink);
    }

//    private byte[] downloadProductionArchive(
//            String downloadUrl
//    ) {
//        HttpHeaders headers = new HttpHeaders();
//
//        if (token_final != null && !token_final.isBlank()) {
//            headers.setBearerAuth(token_final);
//        }
//
//        headers.setAccept(List.of(
//                MediaType.parseMediaType("application/zip"),
//                MediaType.APPLICATION_OCTET_STREAM
//        ));
//
//        ResponseEntity<byte[]> response = restTemplate.exchange(
//                downloadUrl,
//                HttpMethod.GET,
//                new HttpEntity<>(headers),
//                byte[].class
//        );
//
//        byte[] archiveBytes = response.getBody();
//
//        if (archiveBytes == null || archiveBytes.length == 0) {
//            throw new IllegalStateException(
//                    "Archive ZIP vide reçue depuis : " + downloadUrl
//            );
//        }
//
//        /*
//     * Une archive ZIP commence normalement par les octets PK.
//         */
//        boolean isZip
//                = archiveBytes.length >= 4
//                && archiveBytes[0] == 0x50
//                && archiveBytes[1] == 0x4B;
//
//        if (!isZip) {
//            throw new IllegalStateException(
//                    "Le fichier reçu n'est pas une archive ZIP valide"
//            );
//        }
//
//        return archiveBytes;
//    }
//private byte[] downloadProductionArchive(String downloadUrl) {
//
//    try {
//        System.out.println("========================================");
//        System.out.println("URL ZIP RECUE : " + downloadUrl);
//        System.out.println("========================================");
//
//        URI uri = URI.create(downloadUrl);
//
//        System.out.println("URI COMPLETE : " + uri);
//        System.out.println("QUERY        : " + uri.getQuery());
//
//        HttpHeaders headers = new HttpHeaders();
//
//        if (token_final != null && !token_final.isBlank()) {
//            headers.setBearerAuth(token_final);
//        }
//
//        headers.setAccept(List.of(
//                MediaType.parseMediaType("application/zip"),
//                MediaType.APPLICATION_OCTET_STREAM
//        ));
//
//        HttpEntity<Void> entity = new HttpEntity<>(headers);
//
//        ResponseEntity<byte[]> response =
//                restTemplate.exchange(
//                        uri,
//                        HttpMethod.GET,
//                        entity,
//                        byte[].class
//                );
//
//        byte[] archiveBytes = response.getBody();
//
//        if (archiveBytes == null || archiveBytes.length == 0) {
//            throw new IllegalStateException(
//                    "Archive ZIP vide reçue depuis : " + downloadUrl
//            );
//        }
//
//        // Vérification signature ZIP : PK
//        boolean isZip =
//                archiveBytes.length >= 4
//                && archiveBytes[0] == 0x50
//                && archiveBytes[1] == 0x4B;
//
//        if (!isZip) {
//            throw new IllegalStateException(
//                    "Le fichier reçu n'est pas une archive ZIP valide"
//            );
//        }
//
//        System.out.println(
//                "ZIP téléchargé avec succès : "
//                + archiveBytes.length
//                + " octets"
//        );
//
//        return archiveBytes;
//
//    } catch (Exception e) {
//
//        e.printStackTrace();
//
//        throw new IllegalStateException(
//                "Erreur téléchargement ZIP : " + downloadUrl,
//                e
//        );
//    }
//}
//   
private byte[] downloadProductionArchive(String downloadUrl) {

    try {
        URI uri = URI.create(downloadUrl.trim());

        System.out.println("========================================");
        System.out.println("URL ZIP EXACTE : " + uri);
        System.out.println("RAW QUERY      : " + uri.getRawQuery());
        System.out.println("========================================");

        java.net.http.HttpClient client =
                java.net.http.HttpClient.newBuilder()
                        .followRedirects(
                                java.net.http.HttpClient.Redirect.NORMAL
                        )
                        .build();

        java.net.http.HttpRequest request =
                java.net.http.HttpRequest.newBuilder()
                        .uri(uri)
                        .GET()
                        .header("Accept", "*/*")
                        .build();

        java.net.http.HttpResponse<byte[]> response =
                client.send(
                        request,
                        java.net.http.HttpResponse.BodyHandlers.ofByteArray()
                );

        System.out.println(
                "STATUS HTTP : " + response.statusCode()
        );

        System.out.println(
                "CONTENT-TYPE : "
                + response.headers()
                        .firstValue("Content-Type")
                        .orElse("inconnu")
        );

        byte[] archiveBytes = response.body();

        if (response.statusCode() < 200
                || response.statusCode() >= 300) {

            String body = archiveBytes != null
                    ? new String(
                            archiveBytes,
                            java.nio.charset.StandardCharsets.UTF_8
                    )
                    : "";

            System.err.println(
                    "ERREUR SERVEUR : " + body
            );

            throw new IllegalStateException(
                    "Erreur HTTP "
                            + response.statusCode()
                            + " lors du téléchargement du ZIP"
            );
        }

        if (archiveBytes == null || archiveBytes.length == 0) {
            throw new IllegalStateException(
                    "Le ZIP téléchargé est vide"
            );
        }

        // Une archive ZIP commence normalement par PK
        boolean isZip =
                archiveBytes.length >= 2
                && archiveBytes[0] == 0x50
                && archiveBytes[1] == 0x4B;

        if (!isZip) {
            throw new IllegalStateException(
                    "Le fichier reçu n'est pas une archive ZIP"
            );
        }

        System.out.println(
                "ZIP téléchargé avec succès : "
                        + archiveBytes.length
                        + " octets"
        );

        return archiveBytes;

    } catch (Exception e) {

        throw new IllegalStateException(
                "Impossible de télécharger le ZIP depuis : "
                        + downloadUrl,
                e
        );
    }
}

private byte[] extractPdfFromZip(
        byte[] zipBytes,
        String certificateReference
) {

    Path tempZip = null;

    try {

        // Création d'un ZIP temporaire
        tempZip = Files.createTempFile(
                "production-asac-",
                ".zip"
        );

        Files.write(tempZip, zipBytes);

        // Lecture avec ZipFile
        try (
            org.apache.commons.compress.archivers.zip.ZipFile zipFile =
                    org.apache.commons.compress.archivers.zip.ZipFile
                            .builder()
                            .setPath(tempZip)
                            .get()
        ) {

            Enumeration<
                    org.apache.commons.compress.archivers.zip.ZipArchiveEntry
                    > entries = zipFile.getEntries();

            while (entries.hasMoreElements()) {

                org.apache.commons.compress.archivers.zip.ZipArchiveEntry entry =
                        entries.nextElement();

                if (entry.isDirectory()) {
                    continue;
                }

                String fileName = entry.getName();

                System.out.println(
                        ">>> FICHIER ZIP : " + fileName
                );

                String lowerName =
                        fileName.toLowerCase();

                // Recherche du certificat demandé
                if (fileName.contains(certificateReference)
                        && (
                        lowerName.endsWith(".jpeg")
                                || lowerName.endsWith(".jpg")
                )) {

                    System.out.println(
                            ">>> CERTIFICAT TROUVE : "
                                    + fileName
                    );

                    try (
                        InputStream inputStream =
                                zipFile.getInputStream(entry)
                    ) {

                        byte[] imageBytes =
                                inputStream.readAllBytes();

                        System.out.println(
                                ">>> IMAGE EXTRAITE : "
                                        + imageBytes.length
                                        + " octets"
                        );

                        // Votre méthode existante JPEG -> PDF
                        byte[] pdfBytes =
                                convertImageToPdf(imageBytes);

                        System.out.println(
                                ">>> PDF GENERE : "
                                        + pdfBytes.length
                                        + " octets"
                        );

                        return pdfBytes;
                    }
                }
            }
        }

        throw new IllegalStateException(
                "Aucune image trouvée pour : "
                        + certificateReference
        );

    } catch (IOException e) {

        throw new IllegalStateException(
                "Impossible d'extraire le certificat : "
                        + certificateReference,
                e
        );

    } finally {

        if (tempZip != null) {
            try {
                Files.deleteIfExists(tempZip);
            } catch (IOException e) {
                System.err.println(
                        "Impossible de supprimer : "
                                + tempZip
                );
            }
        }
    }
}
@Transactional
public byte[] getPdfBytesZip(String reference) {

    CertificatePlayLoad cert = certificateRepository
            .findByReference(reference)
            .orElseThrow(() ->
                    new CertificateNotFoundException(reference)
            );

    // Si le PDF a déjà été extrait et enregistré,
    // inutile de retélécharger le ZIP.
    if (cert.getPdfBytes() != null
            && cert.getPdfBytes().length > 0) {

        return cert.getPdfBytes();
    }

    if (cert.getProduction() == null) {
        throw new IllegalStateException(
                "Aucune production associée à l'attestation : "
                        + reference
        );
    }

    // 1. Téléchargement du ZIP
    byte[] zipBytes =
            getProductionArchiveBytes(cert.getProduction());

    // 2. Extraction du PDF correspondant
    byte[] pdfBytes =
            extractPdfFromZip(zipBytes, reference);

    // 3. Sauvegarde pour les prochains appels
    cert.setPdfBytes(pdfBytes);
    certificateRepository.save(cert);

    // 4. IMPORTANT : retourner le PDF et NON le ZIP
    return pdfBytes;
}
private byte[] getPdfFromProduction(
        ProductionPayload production,
        String certificateReference
) {

    // Votre méthode existante retourne toujours le ZIP
    byte[] zipBytes = getProductionArchiveBytes(production);

    // Nouvelle méthode : cherche le PDF dans le ZIP
    return extractPdfFromZip(
            zipBytes,
            certificateReference
    );
}

@Transactional
    public byte[] getPdfBytes(Long id) {
        CertificatePlayLoad cert = certificateRepository.findById(id)
                .orElseThrow(() -> new CertificateNotFoundException(id));

        if (cert.getPdfBytes() == null) {
            byte[] pdfBytes = downloadPdf(cert.getDownloadLink());
            cert.setPdfBytes(pdfBytes);
            certificateRepository.save(cert);
            return pdfBytes;
        }
        return cert.getPdfBytes();
    }

    // ════════════════════════════════════════════════════════════════
    // MÉTHODES PRIVÉES
    // ════════════════════════════════════════════════════════════════
    /**
     * Appelle l'API externe avec gestion complète des erreurs et renouvellement
     * automatique du token en cas de 401. Toutes les erreurs sont propagées —
     * aucune n'est avalée silencieusement.
     */
    private ProductionPayloadResponse callExternalApi(InsuranceCertificateRequest request, String username) {

        // ── Authentification initiale si pas de token, ou token d'un autre utilisateur ──
        if (token_final == null || !java.util.Objects.equals(username, tokenOwnerUsername)) {
            try {
                this.JwtLoginCertificate(username);
            } catch (ExternalApiPayloadException e) {
                throw e;  // Déjà bien formatée → on laisse remonter
            } catch (Exception e) {
                log.error("Impossible d'obtenir le token pour [{}] : {}", username, e.getMessage());
                throw new ExternalApiPayloadException(
                        503,
                        new ApiErrorPayloadResponse(
                                "Impossible de s'authentifier auprès de l'API externe",
                                java.util.Map.of("auth", List.of(e.getMessage()))
                        )
                );
            }
        }

        // ── Premier essai ─────────────────────────────────────────────
        try {
            return doPost(request, username, false);

        } catch (HttpClientErrorException ex) {

            // 401 → token expiré : on renouvelle et on réessaie une fois
            if (ex.getStatusCode().value() == 401) {
                log.warn("Token expiré pour [{}], renouvellement en cours...", username);
                try {
                    this.JwtLoginCertificate(username);
                } catch (Exception renewEx) {
                    log.error("Renouvellement du token échoué : {}", renewEx.getMessage());
                    throw new ExternalApiPayloadException(
                            401,
                            new ApiErrorPayloadResponse(
                                    "Session expirée et renouvellement impossible",
                                    java.util.Map.of("auth", List.of(renewEx.getMessage()))
                            )
                    );
                }

                // Second essai après renouvellement
                try {
                    return doPost(request, username, true);
                } catch (HttpClientErrorException retryEx) {
                    log.error("Échec après renouvellement du token [{}] : {}", retryEx.getStatusCode(), retryEx.getResponseBodyAsString());
                    throw new ExternalApiPayloadException(
                            retryEx.getStatusCode().value(),
                            parseErrorBody(retryEx.getResponseBodyAsString())
                    );
                }
            }

            // Autres erreurs 4xx (422, 400, 403...)
            log.error("Erreur client API externe [{}] : {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new ExternalApiPayloadException(
                    ex.getStatusCode().value(),
                    parseErrorBody(ex.getResponseBodyAsString())
            );

        } catch (HttpServerErrorException ex) {
            // Erreurs 5xx de l'API externe
            log.error("Erreur serveur API externe [{}] : {}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new ExternalApiPayloadException(
                    ex.getStatusCode().value(),
                    parseErrorBody(ex.getResponseBodyAsString())
            );
        }
        // Toute autre exception (réseau, timeout...) remonte naturellement
    }

    /**
     * Exécute le POST HTTP vers l'API externe. Lance une
     * HttpClientErrorException / HttpServerErrorException en cas d'erreur HTTP.
     */
//    private ProductionPayloadResponse doPost(InsuranceCertificateRequest request,
//            String email,
//            boolean isRetry) {
//        HttpHeaders headers = new HttpHeaders();
//        headers.set("Content-Type", "application/json;charset=UTF-8");
//        headers.set("Authorization", "Bearer " + token_final);
//        ///mapin cle externe et interne
//        ///
//        ///
//        ///
//        List<ProductionPayloadRequest> productions = request.productions().stream()
//                .map(ZenAttdigAsacMapper::toProductionPayloadRequestFinal)
//                .toList();
//
//        // Résolution de l'agence
//     
//   InsuranceCertificateRequest  request_new=    new InsuranceCertificateRequest(
//                request.office_code(),
//                "117",
//                "cima",
//                //"api",
//                productions
//        );
//   
//        System.out.println("new requette :"+request_new);
//
//        HttpEntity<InsuranceCertificateRequest> httpEntity = new HttpEntity<>(request_new, headers);
//
//        log.debug("[{}] POST {} | payload : {}", isRetry ? "RETRY" : "ESSAI", externalApiUrl, request_new);
//
//        ResponseEntity<ProductionPayloadResponse> response = restTemplate.exchange(
//                externalApiUrl,
//                HttpMethod.POST,
//                httpEntity,
//                ProductionPayloadResponse.class
//        );
//
//        // Réponse 2xx mais body null → erreur métier
//        if (response.getBody() == null || response.getBody().data() == null) {
//            log.error("Réponse 2xx reçue mais body vide de l'API externe");
//            throw new ExternalApiPayloadException(
//                    502,
//                    new ApiErrorPayloadResponse(
//                            "L'API externe a retourné une réponse vide",
//                            java.util.Map.of("response", List.of("body null"))
//                    )
//            );
//        }
//
//        log.info("Réponse API externe reçue avec succès pour [{}]", email);
//        return response.getBody();
//    }
    private ProductionPayloadResponse doPost(InsuranceCertificateRequest request,
            String email,
            boolean isRetry) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json;charset=UTF-8");
        headers.set("Authorization", "Bearer " + token_final);

        // Already prepared once before authentication; retries reuse the same two lines.
        List<ProductionPayloadRequest> productions = request.productions();

        InsuranceCertificateRequest request_new = new InsuranceCertificateRequest(
                request.office_code(),
                "117",
                "cima",
                productions
        );

        System.out.println("new requette :" + request_new);

        HttpEntity<InsuranceCertificateRequest> httpEntity = new HttpEntity<>(request_new, headers);

        log.debug("[{}] POST {} | payload : {}", isRetry ? "RETRY" : "ESSAI", externalApiUrl, request_new);

        // ── ÉTAPE 1 : Récupérer la réponse brute en String ──────────
        ResponseEntity<String> rawResponse = restTemplate.exchange(
                externalApiUrl,
                HttpMethod.POST,
                httpEntity,
                String.class // ← String pour voir le JSON brut
        );

        // ── ÉTAPE 2 : Logger le JSON brut ───────────────────────────
        log.info("=======================================================");
        log.info("RÉPONSE BRUTE API EXTERNE");
        log.info("Status : {}", rawResponse.getStatusCode());
        log.info("Body   : {}", rawResponse.getBody());
        log.info("=======================================================");

        // ── ÉTAPE 2b : Détecter redirect HTML (token expiré côté ASAC) ──
        // L'API ASAC retourne 302 → HTML au lieu de 401 quand le token expire.
        // RestTemplate ne suit pas les redirects POST → on reçoit le HTML ici.
        String rawBody = rawResponse.getBody();
        if (rawBody == null || rawBody.trim().startsWith("<")) {
            log.warn("Réponse HTML détectée (token ASAC expiré, redirect {}). Forçage re-authentification.",
                    rawResponse.getStatusCode());
            this.token_final = null;
            this.tokenOwnerUsername = null;
            throw new HttpClientErrorException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "Token ASAC expiré — réponse HTML reçue au lieu de JSON"
            );
        }

        // ── ÉTAPE 3 : Désérialiser manuellement ─────────────────────
        try {
            ProductionPayloadResponse parsed = objectMapper.readValue(rawBody, ProductionPayloadResponse.class);

            if (parsed == null || parsed.data() == null) {
                log.error("Réponse 2xx reçue mais body vide de l'API externe");
                throw new ExternalApiPayloadException(
                        502,
                        new ApiErrorPayloadResponse(
                                "L'API externe a retourné une réponse vide",
                                java.util.Map.of("response", List.of("body null"))
                        )
                );
            }

            log.info("Désérialisation réussie pour [{}]", email);
            return new ProductionPayloadResponse(parsed.status(), parsed.message(), parsed.data(), rawBody);

        } catch (ExternalApiPayloadException e) {
            throw e;  // déjà formatée, on laisse remonter
        } catch (Exception e) {
            log.error("Erreur désérialisation réponse API externe : {}", e.getMessage());
            log.error("JSON brut reçu : {}", rawBody);
            throw new ExternalApiPayloadException(
                    502,
                    new ApiErrorPayloadResponse(
                            "Impossible de parser la réponse de l'API externe",
                            java.util.Map.of("parse", List.of(e.getMessage()))
                    )
            );
        }
    }

    
    private byte[] convertImageToPdf(byte[] imageBytes) {

    try (
            org.apache.pdfbox.pdmodel.PDDocument document =
                    new org.apache.pdfbox.pdmodel.PDDocument();

            ByteArrayOutputStream output =
                    new ByteArrayOutputStream()
    ) {

        org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image =
                org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
                        .createFromStream(
                                document,
                                new ByteArrayInputStream(imageBytes)
                        );

        float width = image.getWidth();
        float height = image.getHeight();

        org.apache.pdfbox.pdmodel.common.PDRectangle pageSize =
                new org.apache.pdfbox.pdmodel.common.PDRectangle(
                        width,
                        height
                );

        org.apache.pdfbox.pdmodel.PDPage page =
                new org.apache.pdfbox.pdmodel.PDPage(pageSize);

        document.addPage(page);

        try (
                org.apache.pdfbox.pdmodel.PDPageContentStream contentStream =
                        new org.apache.pdfbox.pdmodel.PDPageContentStream(
                                document,
                                page
                        )
        ) {

            contentStream.drawImage(
                    image,
                    0,
                    0,
                    width,
                    height
            );
        }

        document.save(output);

        byte[] pdfBytes = output.toByteArray();

        System.out.println(
                ">>> PDF GENERE : "
                        + pdfBytes.length
                        + " octets"
        );

        return pdfBytes;

    } catch (IOException e) {

        throw new IllegalStateException(
                "Impossible de convertir l'image en PDF",
                e
        );
    }
}
    
//    private byte[] convertImageToPdf(byte[] imageBytes) {
//
//    try (
//            org.apache.pdfbox.pdmodel.PDDocument document =
//                    new org.apache.pdfbox.pdmodel.PDDocument();
//
//            ByteArrayOutputStream output =
//                    new ByteArrayOutputStream()
//    ) {
//
//        org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image =
//                org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
//                        .createFromStream(
//                                document,
//                                new ByteArrayInputStream(imageBytes)
//                        );
//
//        float width = image.getWidth();
//        float height = image.getHeight();
//
//        org.apache.pdfbox.pdmodel.common.PDRectangle pageSize =
//                new org.apache.pdfbox.pdmodel.common.PDRectangle(
//                        width,
//                        height
//                );
//
//        org.apache.pdfbox.pdmodel.PDPage page =
//                new org.apache.pdfbox.pdmodel.PDPage(pageSize);
//
//        document.addPage(page);
//
//        try (
//                org.apache.pdfbox.pdmodel.PDPageContentStream contentStream =
//                        new org.apache.pdfbox.pdmodel.PDPageContentStream(
//                                document,
//                                page
//                        )
//        ) {
//
//            contentStream.drawImage(
//                    image,
//                    0,
//                    0,
//                    width,
//                    height
//            );
//        }
//
//        document.save(output);
//
//        byte[] pdfBytes = output.toByteArray();
//
//        System.out.println(
//                ">>> PDF GENERE : "
//                        + pdfBytes.length
//                        + " octets"
//        );
//
//        return pdfBytes;
//
//    } catch (IOException e) {
//
//        throw new IllegalStateException(
//                "Impossible de convertir l'image en PDF",
//                e
//        );
//    }
//}
//    
    /**
     * Télécharge un PDF depuis l'URL distante.
     */
    private byte[] downloadPdf(String downloadUrl) {
        if (downloadUrl == null || downloadUrl.isBlank()) {
            throw new ExternalApiPayloadException(502, new ApiErrorPayloadResponse(
                    "Aucun lien de document disponible auprès d'ASAC.", java.util.Map.of()));
        }
        URI documentUri = URI.create(downloadUrl.trim());
        String query = documentUri.getRawQuery();
        boolean signedLink = query != null
                && java.util.regex.Pattern.compile("(^|&)signature=").matcher(query).find();
        HttpHeaders headers = new HttpHeaders();
        // Comme l'aperçu : la signature autorise le document. Le jeton partagé
        // peut appartenir à un autre bureau et ne doit pas modifier ce contexte.
        if (!signedLink && token_final != null && !token_final.isBlank()) {
            headers.setBearerAuth(token_final);
        }
        headers.setAccept(List.of(MediaType.APPLICATION_PDF, MediaType.IMAGE_JPEG, MediaType.IMAGE_PNG));

        ResponseEntity<byte[]> response;
        try {
            // Le lien signé est déjà encodé par ASAC : ne pas le réencoder.
            response = restTemplate.exchange(
                    documentUri,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    byte[].class
            );
        } catch (org.springframework.web.client.RestClientResponseException ex) {
            // Une erreur ASAC ne signifie pas que la session locale est expirée.
            throw new ExternalApiPayloadException(502, new ApiErrorPayloadResponse(
                    "Le document est indisponible auprès d'ASAC (HTTP "
                            + ex.getStatusCode().value() + "). Veuillez réessayer.",
                    java.util.Map.of()));
        }

        if (response.getBody() == null) {
            throw new RuntimeException("PDF vide reçu depuis : " + downloadUrl);
        }

        byte[] bytes = response.getBody();
        boolean pdf = bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
        boolean jpeg = bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255;
        boolean png = bytes.length >= 8 && (bytes[0] & 255) == 137 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        if (!pdf && !jpeg && !png) throw new IllegalStateException("Le lien individuel n'a pas retourné un document PDF, JPEG ou PNG.");
        return bytes;
    }

    /**
     * Parse le corps JSON d'une erreur de l'API externe (RFC 7807 + ASAC).
     * Extrait le tableau errors[] pour afficher tous les messages de
     * validation.
     */
    private ApiErrorPayloadResponse parseErrorBody(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return new ApiErrorPayloadResponse("Erreur inattendue de l'API externe", java.util.Map.of());
        }
        try {
            var node = objectMapper.readTree(responseBody);

            // Message général (top-level)
            String message = "Erreur de validation";
            if (node.has("detail") && !node.get("detail").isNull()) {
                message = node.get("detail").asText();
            } else if (node.has("title") && !node.get("title").isNull()) {
                message = node.get("title").asText();
            } else if (node.has("message") && !node.get("message").isNull()) {
                message = node.get("message").asText();
            }

            // Traduction des messages ASAC en français clair
            message = translateAsacMessage(message);

            // Extraire le tableau errors[] de l'API ASAC
            java.util.Map<String, List<String>> errorsMap = new java.util.LinkedHashMap<>();
            if (node.has("errors") && node.get("errors").isArray()) {
                for (var errorNode : node.get("errors")) {
                    // Clé = pointer sans / initial, / remplacé par .
                    // ex: /productions/0/vehicle_energy → productions.0.vehicle_energy
                    String field = "général";
                    if (errorNode.has("source") && errorNode.get("source").has("pointer")) {
                        String pointer = errorNode.get("source").get("pointer").asText();
                        field = pointer.startsWith("/") ? pointer.substring(1).replace("/", ".") : pointer.replace("/", ".");
                    }
                    String detail = errorNode.has("detail")
                            ? errorNode.get("detail").asText()
                            : "Erreur inconnue";
                    errorsMap.computeIfAbsent(field, k -> new java.util.ArrayList<>()).add(detail);
                }
                // Si le message général est générique, utiliser le premier message spécifique
                if (!errorsMap.isEmpty() && message.toLowerCase().contains("invalid")) {
                    message = errorsMap.values().iterator().next().get(0);
                }
            }

            log.warn("Erreur API externe parsée : {} | {} erreur(s) détaillée(s)", message, errorsMap.size());
            return new ApiErrorPayloadResponse(message, errorsMap);

        } catch (Exception e) {
            log.warn("Impossible de parser le corps de l'erreur : {}", responseBody);
            return new ApiErrorPayloadResponse(
                    "Erreur inattendue de l'API externe",
                    java.util.Map.of("général", List.of(responseBody.length() > 300 ? responseBody.substring(0, 300) : responseBody))
            );
        }
    }

    // ════════════════════════════════════════════════════════════════
    // TRADUCTION DES MESSAGES ASAC EN FRANÇAIS
    // ════════════════════════════════════════════════════════════════
    private String translateAsacMessage(String msg) {
        if (msg == null) {
            return "Erreur inconnue";
        }
        String lower = msg.toLowerCase();
        if (lower.contains("unauthorized") || lower.contains("not authorized") || lower.contains("forbidden")) {
            return "Action non autorisée — votre compte ne dispose pas des droits nécessaires pour effectuer cette opération sur ce certificat.";
        }
        if (lower.contains("not found") || lower.contains("introuvable")) {
            return "Certificat introuvable — vérifiez la référence saisie.";
        }
        if (lower.contains("already") && (lower.contains("suspended") || lower.contains("suspendu"))) {
            return "Ce certificat est déjà suspendu.";
        }
        if (lower.contains("already") && (lower.contains("cancelled") || lower.contains("annulé") || lower.contains("cancel"))) {
            return "Ce certificat est déjà annulé.";
        }
        if (lower.contains("already") && (lower.contains("resiliated") || lower.contains("résilié") || lower.contains("resili"))) {
            return "Ce certificat est déjà résilié.";
        }
        if (lower.contains("token") || lower.contains("expired") || lower.contains("expiré")) {
            return "Session expirée — veuillez vous reconnecter.";
        }
        if (lower.contains("invalid") && lower.contains("state")) {
            return "L'état actuel du certificat ne permet pas cette action.";
        }
        if (lower.contains("invalid")) {
            return "Données invalides — " + msg;
        }
        // Retourne le message original si aucune correspondance
        return msg;
    }

    // ════════════════════════════════════════════════════════════════
    // UTILITAIRES
    // ════════════════════════════════════════════════════════════════
    @Transactional
    public List<Infos_AdministrateurAgencePayLoad> create(String username) {
        return administrateurAgencePayLoadRepository.findByUsername(username)
                .map(List::of)
                .orElseGet(() -> {
                    Infos_AdministrateurAgencePayLoad infos = new Infos_AdministrateurAgencePayLoad();
                    infos.setCodeAgence(1000);
                    infos.setOffice_code("BD1000");
                    infos.setLibelleAgence("bureau direct office");
                    infos.setClientName("bds nyoue");
                    infos.setUsername(username);
                    infos.setLogin("AdminBio2");

                    return List.of(administrateurAgencePayLoadRepository.save(infos));
                });
    }

    static String normalizePoliceNumber(String input) {
        if (input == null || input.isBlank() || input.length() > 100) {
            throw new IllegalArgumentException("Numéro de police obligatoire (100 caractères maximum).");
        }
        String value = input.trim().replaceAll("\\s*-\\s*", "-");
        if (!value.matches("[0-9]+-[0-9]+(?:-[0-9]+)?")) {
            throw new IllegalArgumentException("Format attendu : intermédiaire-police ou intermédiaire-police-avenant.");
        }
        return value;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public InsuranceCertificateRequest checkPolice(String policeNumber, String username) {
//        String normalizedPolice = normalizePoliceNumber(policeNumber);
//        if (username == null || username.isBlank()) {
//            throw new IllegalArgumentException("Le compte ASAC est obligatoire.");
//        }
//        List<ZenAttdigAsac> all = zenAttdigAsacRepository.findByPoliceDecompose(normalizedPolice);
 String[] parts = normalizePoliceNumber(policeNumber).split("-");
    if (parts.length < 2) {
        throw new IllegalArgumentException("Format police invalide: " + policeNumber);
    }
    
    Long    codeinte = Long.parseLong(parts[0].trim());   // ✅ NUMBER Oracle
    Long    numepoli = Long.parseLong(parts[1].trim());   // ✅ NUMBER Oracle
    Integer numeaven = parts.length >= 3 
                       ? Integer.parseInt(parts[2].trim()) 
                       : null;                            // ✅ null si pas d'avenant

    log.debug("checkPolice → codeinte={} | numepoli={} | numeaven={}", 
              codeinte, numepoli, numeaven);

    // ✅ Appel avec types NUMBER corrects → index Oracle utilisés
    List<ZenAttdigAsac> all  = zenAttdigAsacRepository
                              .findByPoliceDecompose(codeinte, numepoli, numeaven);

        List<ProductionPayloadRequest> productions = all.stream()
                .map(ZenAttdigAsacMapper::toProductionPayloadRequest)
                .toList();

        // Résolution de l'agence
        Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository
                .findByUsername(username)
                .orElseThrow(() -> new RuntimeException(
                "Login introuvable, veuillez contacter votre administrateur"));
        return rcAudit.capture(new InsuranceCertificateRequest(
                infos.getOffice_code(), "117", "cima", productions), username);
    }

    // ════════════════════════════════════════════════════════════════
    // DÉDUCTION STOCK — appelé automatiquement après chaque production
    // ════════════════════════════════════════════════════════════════
    /**
     * Déduit du stock le nombre d'attestations produites.
     *
     * Stratégie : 1. Cherche un stock spécifique (certTypeCode +
     * certVariantCode) pour ce bureau. 2. Si absent, remonte au stock global
     * (certTypeCode IS NULL). 3. Si stock insuffisant : log un avertissement —
     * la production est déjà confirmée côté API externe, on ne bloque pas mais
     * le statut passe à RUPTURE.
     */
    private void deduireStockProduction(ProductionPayload production, String username) {
        if (production == null || production.getOfficeCode() == null) {
            return;
        }

        int quantite = production.getQuantity() != null ? production.getQuantity() : 0;
        if (quantite <= 0) {
            return;
        }

        // Déterminer type/variante depuis le premier certificat (homogènes dans une prod)
        String certTypeCode = null;
        String certVariantCode = null;
        if (production.getCertificates() != null && !production.getCertificates().isEmpty()) {
            CertificatePlayLoad premier = production.getCertificates().get(0);
            certTypeCode = premier.getCertTypeCode();
            certVariantCode = premier.getCertVariantCode();
        }

        try {
            stockService.deduireStock(
                    production.getOfficeCode(),
                    certTypeCode,
                    certVariantCode,
                    quantite,
                    production.getReference(),
                    username
            );
            log.info("Stock déduit : bureau={} | type={} | quantité={} | réf={}",
                    production.getOfficeCode(), certTypeCode, quantite, production.getReference());

        } catch (StockInsuffisantException e) {
            // La production est déjà créée côté API — on logue sans bloquer
            log.warn("STOCK INSUFFISANT : bureau={} | type={} | demandé={} | disponible={} | réf={}",
                    e.getOfficeCode(), e.getCertTypeCode(), e.getDemande(), e.getDisponible(),
                    production.getReference());

        } catch (Exception e) {
            // Pas de stock configuré pour ce bureau — log info, pas d'erreur bloquante
            log.info("Aucun stock configuré pour bureau={} | type={} — production enregistrée sans déduction.",
                    production.getOfficeCode(), certTypeCode);
        }
    }

    // ════════════════════════════════════════════════════════════════
    // INFO CERTIFICAT PAR RÉFÉRENCE (pour la modale de confirmation)
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public CertificateInfoDTO getCertificateInfo(String reference) {
        CertificatePlayLoad cert = certificateRepository.findByReference(reference)
                .orElseThrow(() -> new CertificateNotFoundException(reference));
        return CertificateInfoDTO.from(cert);
    }

    // ════════════════════════════════════════════════════════════════
    // TOUS LES CERTIFICATS D'UNE POLICE (flotte)
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public List<CertificateInfoDTO> getCertificatesByPolice(String policeNumber) {
        return certificateRepository.findByPoliceNumberIgnoreCase(policeNumber.trim())
                .stream()
                .map(cert -> CertificateInfoDTO.from(cert))
                .toList();
    }

    // ════════════════════════════════════════════════════════════════
    // RECHERCHE PAR TYPE (REFERENCE | POLICE | PLATE)
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public CertificateInfoDTO getCertificateInfoBySearch(String type, String value, String plate) {
        CertificatePlayLoad cert = switch (type.toUpperCase()) {

            case "POLICE" -> {
                if (plate != null && !plate.isBlank()) {
                    // Flotte : police + immatriculation
                    yield certificateRepository
                    .findFirstByPoliceNumberAndLicencePlate(value.trim(), plate.trim())
                    .orElseThrow(() -> new CertificateNotFoundException(
                    "Police " + value + " / Plaque " + plate));
                } else {
                    // Mono : premier certificat de cette police
                    yield certificateRepository
                    .findFirstByPoliceNumberOrderByIdDesc(value.trim())
                    .orElseThrow(() -> new CertificateNotFoundException("Police " + value));
                }
            }

            case "PLATE" ->
                certificateRepository
                .findFirstByLicencePlateOrderByIdDesc(value.trim())
                .orElseThrow(() -> new CertificateNotFoundException("Plaque " + value));

            default ->
                certificateRepository
                .findByReference(value.trim())
                .orElseThrow(() -> new CertificateNotFoundException(value));
        };

        return CertificateInfoDTO.from(cert);
    }

    // ════════════════════════════════════════════════════════════════
    // MOTIFS PAR TYPE
    // ════════════════════════════════════════════════════════════════
    @Transactional(readOnly = true)
    public List<MotifActionDTO> getMotifsByType(String typeAction) {
        return motifActionRepository.findByTypeActionAndActif(typeAction.toUpperCase(), 1)
                .stream()
                .map(m -> new MotifActionDTO(m.getCode(), m.getTypeAction(), m.getLibelle()))
                .toList();
    }

    // ════════════════════════════════════════════════════════════════
    // SUSPENSION
    // ════════════════════════════════════════════════════════════════
    @Transactional
    public ActionResponse suspendCertificate(String reference, SuspendCancelRequest req, String username) {
        return executeAction("SUSPENSION", suspendApiUrl, reference, req, username);
    }

    // ════════════════════════════════════════════════════════════════
    // ANNULATION
    // ════════════════════════════════════════════════════════════════
    @Transactional
    public ActionResponse cancelCertificate(String reference, SuspendCancelRequest req, String username) {
        return executeAction("ANNULATION", cancelApiUrl, reference, req, username);
    }

    // ════════════════════════════════════════════════════════════════
    // RESILIATION — même endpoint que cancel, type_action différent
    // ════════════════════════════════════════════════════════════════
    @Transactional
    public ActionResponse resiliationCertificate(String reference, SuspendCancelRequest req, String username) {
        return executeAction("RESILIATION", cancelApiUrl, reference, req, username);
    }

    /**
     * Exécute un POST suspend ou cancel sur l'API ppeatt-api.asac.cm, avec
     * renouvellement automatique du token en cas de 401.
     */
    private ActionResponse executeAction(String typeAction, String urlTemplate,
            String reference, SuspendCancelRequest req, String username) {

        Infos_AdministrateurAgencePayLoad agent = administrateurAgencePayLoadRepository
                .findByUsername(username)
                .orElseThrow(() -> new ExternalApiPayloadException(404,
                new ApiErrorPayloadResponse("Utilisateur introuvable",
                        java.util.Map.of("username", List.of(username)))));

        MotifAction motif = motifActionRepository.findById(req.motifCode())
                .orElseThrow(() -> new ExternalApiPayloadException(400,
                new ApiErrorPayloadResponse("Code motif invalide",
                        java.util.Map.of("motifCode", List.of(req.motifCode())))));

        if (token_final == null || !java.util.Objects.equals(username, tokenOwnerUsername)) {
            try {
                JwtLoginCertificate(username);
            } catch (Exception e) {
                throw new ExternalApiPayloadException(503,
                        new ApiErrorPayloadResponse("Impossible de s'authentifier",
                                java.util.Map.of("auth", List.of(e.getMessage()))));
            }
        }

        String url = urlTemplate.replace("{ref}", reference);
        String apiReponse;
        int httpStatus;

        try {
            httpStatus = callActionApi(url, req.motifCode(), false);
            apiReponse = "OK";
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode().value() == 401) {
                try {
                    JwtLoginCertificate(username);
                } catch (Exception e) {
                    throw new ExternalApiPayloadException(401,
                            new ApiErrorPayloadResponse("Session expirée",
                                    java.util.Map.of("auth", List.of(e.getMessage()))));
                }
                try {
                    httpStatus = callActionApi(url, req.motifCode(), true);
                    apiReponse = "OK";
                } catch (HttpClientErrorException retryEx) {
                    httpStatus = retryEx.getStatusCode().value();
                    apiReponse = retryEx.getResponseBodyAsString();
                    saveHistorique(typeAction, reference, motif, agent, apiReponse);
                    throw new ExternalApiPayloadException(httpStatus, parseErrorBody(apiReponse));
                }
            } else {
                httpStatus = ex.getStatusCode().value();
                apiReponse = ex.getResponseBodyAsString();
                saveHistorique(typeAction, reference, motif, agent, apiReponse);
                throw new ExternalApiPayloadException(httpStatus, parseErrorBody(apiReponse));
            }
        }

        saveHistorique(typeAction, reference, motif, agent, apiReponse);
        updateCertificateState(reference, typeAction);

        return new ActionResponse(
                httpStatus == 200 ? 200 : httpStatus,
                typeAction + "_OK",
                reference,
                typeAction,
                motif.getCode(),
                motif.getLibelle()
        );
    }

    /** Exactly the documented four fields. Only a rejected 401 can be retried automatically. */
    public String requestReinstatement(String reference, service_administration_api.DTO.pooltpv.ReinstateRequest body, String username) {
        String token;
        // Bind this operation to its authenticated ASAC user, independent of the shared cache.
        try { token = JwtLoginCertificate(username); }
        catch (Exception auth) { throw new ReinstatementException(503,"AUTH_FAILED"); }
        String url = org.springframework.web.util.UriComponentsBuilder.fromUriString(reinstateApiUrl)
                .buildAndExpand(Map.of("ref",reference)).encode().toUriString();
        for (int attempt=0; attempt<2; attempt++) {
            HttpHeaders headers = new HttpHeaders(); headers.setContentType(MediaType.APPLICATION_JSON); headers.setBearerAuth(token);
            try {
                ResponseEntity<String> response = restTemplate.exchange(url,HttpMethod.POST,new HttpEntity<>(body,headers),String.class);
                if (response.getStatusCode().value() != 201 || response.getBody() == null)
                    throw new ReinstatementException(502,"INVALID_RESPONSE");
                return response.getBody();
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode().value() == 401 && attempt == 0) {
                    try { token = JwtLoginCertificate(username); }
                    catch (Exception auth) { throw new ReinstatementException(401,"AUTH_FAILED"); }
                    continue;
                }
                throw e;
            }
        }
        throw new ReinstatementException(401,"AUTH_FAILED");
    }

    private void updateCertificateState(String reference, String typeAction) {
        certificateRepository.findByReference(reference).ifPresent(cert -> {
            switch (typeAction) {
                case "SUSPENSION" -> {
                    cert.setStateName("suspended");
                    cert.setStateLabel("Suspendu");
                }
                case "ANNULATION" -> {
                    cert.setStateName("cancelled");
                    cert.setStateLabel("Annulé");
                }
                case "RESILIATION" -> {
                    cert.setStateName("terminated");
                    cert.setStateLabel("Résilié");
                }
                default -> {
                }
            }
            certificateRepository.save(cert);
        });
    }

    @PostConstruct
    @Transactional
    public void syncCertificateStatesFromHistorique() {
        try {
            List<HistoriqueAction> all = historiqueActionRepository.findAll();
            // Garder seulement la dernière action par certificat
            Map<String, HistoriqueAction> latestByRef = all.stream()
                    .collect(Collectors.toMap(
                            HistoriqueAction::getCertificateReference,
                            h -> h,
                            (a, b) -> a.getDateAction().isAfter(b.getDateAction()) ? a : b
                    ));

            int updated = 0;
            for (HistoriqueAction h : latestByRef.values()) {
                if ("MISE_VIGUEUR".equals(h.getTypeAction()) && !"REPLACED".equals(h.getStatutApres())) continue;
                String stateName = switch (h.getTypeAction()) {
                    case "MISE_VIGUEUR" -> "replaced";
                    case "SUSPENSION" ->
                        "suspended";
                    case "ANNULATION" ->
                        "cancelled";
                    case "RESILIATION" ->
                        "terminated";
                    default ->
                        null;
                };
                if (stateName == null) {
                    continue;
                }

                String stateLabel = switch (stateName) {
                    case "replaced" -> "Remplacée";
                    case "suspended" ->
                        "Suspendu";
                    case "cancelled" ->
                        "Annulé";
                    case "terminated" ->
                        "Résilié";
                    default ->
                        stateName;
                };

                Optional<CertificatePlayLoad> optCert
                        = certificateRepository.findByReference(h.getCertificateReference());
                if (optCert.isPresent()) {
                    CertificatePlayLoad cert = optCert.get();
                    cert.setStateName(stateName);
                    cert.setStateLabel(stateLabel);
                    certificateRepository.save(cert);
                    updated++;
                }
            }
            log.info("[SYNC] États certificats synchronisés depuis historique : {} mis à jour", updated);
        } catch (Exception e) {
            log.warn("[SYNC] Erreur lors de la synchronisation des états : {}", e.getMessage());
        }
    }

    private int callActionApi(String url, String motifCode, boolean isRetry) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json;charset=UTF-8");
        headers.set("Authorization", "Bearer " + token_final);

        String body = "{\"reason\":\"" + motifCode + "\"}";
        HttpEntity<String> entity = new HttpEntity<>(body, headers);

        log.debug("[{}] POST {} | reason={}", isRetry ? "RETRY" : "ESSAI", url, motifCode);

        ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        return resp.getStatusCode().value();
    }

    private void saveHistorique(String typeAction, String reference,
            MotifAction motif,
            Infos_AdministrateurAgencePayLoad agent,
            String reponseApi) {
        HistoriqueAction h = new HistoriqueAction();
        h.setCertificateReference(reference);
        h.setTypeAction(typeAction);
        h.setMotifCode(motif.getCode());
        h.setMotifLibelle(motif.getLibelle());
        h.setUsernameExecutant(agent.getUsername());
        h.setProfilExecutant(agent.getProfilAgent());
        h.setOfficeCode(agent.getOffice_code());
        h.setStatutApres(switch (typeAction) {
            case "SUSPENSION" ->
                "SUSPENDED";
            case "RESILIATION" ->
                "RESILIATED";
            default ->
                "CANCELLED";
        });
        h.setReponseApi(reponseApi != null && reponseApi.length() > 500
                ? reponseApi.substring(0, 500) : reponseApi);
        historiqueActionRepository.save(h);
    }

    @Transactional(readOnly = true)
    public List<HistoriqueActionDTO> getHistoriqueByReference(String reference) {
        return toDTO(historiqueActionRepository.findByCertificateReferenceOrderByDateActionDesc(reference));
    }

    @Transactional(readOnly = true)
    public List<HistoriqueActionDTO> getHistoriqueByOffice(String officeCode) {
        return toDTO(historiqueActionRepository.findByOfficeCodeOrderByDateActionDesc(officeCode));
    }

    @Transactional(readOnly = true)
    public List<HistoriqueActionDTO> getHistoriqueByOfficeAndType(String officeCode, String typeAction) {
        return toDTO(historiqueActionRepository.findByOfficeCodeAndTypeActionOrderByDateActionDesc(officeCode, typeAction.toUpperCase()));
    }

    private List<HistoriqueActionDTO> toDTO(List<HistoriqueAction> actions) {
        java.util.Map<String, String> nameMap = administrateurAgencePayLoadRepository.findAll()
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        Infos_AdministrateurAgencePayLoad::getUsername,
                        i -> (i.getClientName() != null && !i.getClientName().isBlank())
                        ? i.getClientName()
                        : (i.getLibelleAgence() != null ? i.getLibelleAgence() : i.getUsername()),
                        (a, b) -> a
                ));
        return actions.stream().map(h -> new HistoriqueActionDTO(
                h.getId(),
                h.getCertificateReference(),
                h.getTypeAction(),
                h.getMotifCode(),
                h.getMotifLibelle(),
                h.getUsernameExecutant(),
                nameMap.getOrDefault(h.getUsernameExecutant(), h.getUsernameExecutant()),
                h.getProfilExecutant(),
                h.getOfficeCode(),
                h.getStatutAvant(),
                h.getStatutApres(),
                h.getReponseApi(),
                h.getDateAction()
        )).collect(java.util.stream.Collectors.toList());
    }

    public String getNatureDocument(String code) {
        return switch (code) {
            case "J" ->
                "JAUNE";
            case "R" ->
                "ROSE";
            case "B" ->
                "BLEU";
            case "V" ->
                "VERT";
            default ->
                throw new IllegalArgumentException("Code nature document inconnu : " + code);
        };
    }
}//package service_administration_api.service;
//
//import com.fasterxml.jackson.databind.ObjectMapper;
//import java.net.URI;
//import java.net.http.HttpClient;
//import java.net.http.HttpRequest;
//import java.net.http.HttpResponse;
//import java.time.Duration;
//import java.time.LocalDate;
//import java.util.List;
//import java.util.Optional;
//import lombok.extern.slf4j.Slf4j;
//import oracle.security.crypto.cert.PKIX;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.http.HttpEntity;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.HttpMethod;
//import org.springframework.http.MediaType;
//import org.springframework.http.ResponseEntity;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Transactional;
//import org.springframework.web.client.HttpClientErrorException;
//import org.springframework.web.client.RestTemplate;
//
//import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.InsuranceCertificateRequest;
//import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.LoginRequest;
//import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.LoginCertificatRequest;
//import service_administration_api.DTO.pooltpv.ResponseApi.RequestApiPoolTPV.ProductionPayloadRequest;
//import service_administration_api.DTO.pooltpv.ResponseApiPoolTPV.ProductionPayloadResponse;
//import service_administration_api.entite.AttestationRisque;
//import service_administration_api.entite.NatureDocument;
//import service_administration_api.entite.pooltpv.CertificatePlayLoad;
//import service_administration_api.entite.Police;
//import service_administration_api.entite.ZenAttdigAsac;
//import service_administration_api.entite.pooltpv.ProductionPayload;
//import service_administration_api.exception.ApiErrorPayloadResponse;
//import service_administration_api.exception.CertificateNotFoundException;
//import service_administration_api.exception.ExternalApiPayloadException;
//import service_administration_api.exception.UserNotFoundException;
//
//import service_administration_api.mapper.ProductionMapper;
//import service_administration_api.repository.AttestationRisqueRepository;
//import service_administration_api.repository.NatureDocumentRepository;
//import service_administration_api.mapper.ZenAttdigAsacMapper;
//import service_administration_api.repository.poolTPV.CertificateRepository;
//import service_administration_api.repository.poolTPV.ProductionPayloadRepository;
//import service_administration_api.entite.pooltpv.Infos_AdministrateurAgencePayLoad;
//import service_administration_api.repository.ZenAttdigAsacRepository;
//import service_administration_api.repository.poolTPV.Infos_AdministrateurAgencePayLoadRepository;
//
//@Service
//@Transactional
//@Slf4j
//public class CertificateService {
//
//    private final RestTemplate restTemplate;
//    private final ProductionPayloadRepository productionRepository;
//    private final CertificateRepository certificateRepository;
//    private final ZenAttdigAsacRepository zenAttdigAsacRepository;
//    private final AttestationRisqueRepository attestationRisqueRepository;
//    private final NatureDocumentRepository natureDocumentRepository;
//    private final Infos_AdministrateurAgencePayLoadRepository administrateurAgencePayLoadRepository;
//
//    private final ProductionMapper mapper;
//    private final ObjectMapper objectMapper;   // ← pour parser les erreurs JSON
//
//    @Value("${api.external.url.production}")
//    private String externalApiUrl;
//
//    @Value("${api.external.token}")
//    private String apiTokenUrl;
//
//    private String token_final = null;
//// HttpClient unique et réutilisable (avec timeout)
//    private final HttpClient httpClient = HttpClient.newBuilder()
//            .connectTimeout(Duration.ofSeconds(10))
//            .build();
//
//    // ── Constructeur (injection par constructeur) ─────────────────
//    public CertificateService(RestTemplate restTemplate,
//            ProductionPayloadRepository productionRepository,
//            CertificateRepository certificateRepository,
//            ProductionMapper mapper,
//            ObjectMapper objectMapper, ZenAttdigAsacRepository zenAttdigAsacRepository, AttestationRisqueRepository attestationRisqueRepository, NatureDocumentRepository natureDocumentRepository, Infos_AdministrateurAgencePayLoadRepository administrateurAgencePayLoadRepository) {
//        this.restTemplate = restTemplate;
//        this.productionRepository = productionRepository;
//        this.certificateRepository = certificateRepository;
//        this.mapper = mapper;
//        this.objectMapper = objectMapper;
//        this.zenAttdigAsacRepository = zenAttdigAsacRepository;
//        this.attestationRisqueRepository = attestationRisqueRepository;
//        this.natureDocumentRepository = natureDocumentRepository;
//        this.administrateurAgencePayLoadRepository = administrateurAgencePayLoadRepository;
//    }
//
//    public List<Infos_AdministrateurAgencePayLoad> create(String email) {
//        Optional<Infos_AdministrateurAgencePayLoad> infos = administrateurAgencePayLoadRepository.findByEmail(email);
//        if (infos.isPresent()) {
//            return List.of(infos.get());
//        }
//        Infos_AdministrateurAgencePayLoad infosagence = new Infos_AdministrateurAgencePayLoad();
//
//        infosagence.setCodeAgence(1000);
//        infosagence.setLibelleAgence("bureau direct office");
//        infosagence.setClientName("bds nyoue");
//        infosagence.setEmail(email);
//        infosagence.setPassword("alice18121993@ASAC");
//        return List.of(this.administrateurAgencePayLoadRepository.save(infosagence));
//    }
//
//    public String JwtLoginCertificate(String email) throws Exception {
//        Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository.findByEmail(email)
//                .orElseThrow(() -> new UserNotFoundException("USER EXIST ... PLEASE CONTACT YOUR ADMINISTRATEUR"));
//        LoginCertificatRequest loginCertificatRequest = new LoginCertificatRequest(email, infos.getPassword(), infos.getClientName(), infos.getExpiresAt());
//
//        String requestBody = objectMapper.writeValueAsString(loginCertificatRequest);
//
//        HttpRequest request = HttpRequest.newBuilder()
//                .uri(URI.create(apiTokenUrl))
//                .header("Content-Type", "application/json;charset=UTF-8")
//                .timeout(Duration.ofSeconds(10))
//                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
//                .build();
//
//        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
//
//        if (response.statusCode() != 200) {
//            throw new RuntimeException("Login échoué [" + response.statusCode() + "] : " + response.body());
//        }
//
//        log.info("Login PoolTPV réussi");
//        this.token_final = objectMapper.readTree(response.body()).get("token").asText();
//        return this.token_final;
//    }
//
//    // ════════════════════════════════════════════════════════════════
//    // MÉTHODE 1 — Appelée par POST /api/v1/certificates
//    // ════════════════════════════════════════════════════════════════
//    /**
//     * ÉTAPE 1 : Envoie la demande à l'API externe ÉTAPE 2 : Sauvegarde la
//     * production en Oracle ÉTAPE 3 : Télécharge chaque PDF et le stocke en
//     * Oracle (BLOB)
//     */
//    public ProductionPayloadResponse sendAndSave(InsuranceCertificateRequest request) {
//        //recuperons l adress mail par le code 
//          Infos_AdministrateurAgencePayLoad infos = administrateurAgencePayLoadRepository.findByCodeAgence(Integer.parseInt(request.officeCode()))
//                .orElseThrow(() -> new RuntimeException("Code Agence Not Found ... PLEASE CONTACT YOUR ADMINISTRATEUR"));
//          //String email=infos.getEmail();
//     
//        // ── ÉTAPE 1 : Appel API externe ──────────────────────────────
//        ProductionPayloadResponse apiResponse = callExternalApi(request,infos.getEmail());
//
//        if (apiResponse == null || apiResponse.data() == null) {
//            throw new RuntimeException("Réponse vide de l'API externe");
//        }
//
//        // ── ÉTAPE 2 : Sauvegarde en Oracle ───────────────────────────
//        // Convertit le record ProductionData → entité JPA (avec ses certificats)
//        ProductionPayload productionEntity
//                = mapper.apiResponseToEntity(apiResponse.data());
//
//        // INSERT INTO PRODUCTIONS + INSERT INTO CERTIFICATES (cascade)
//        ProductionPayload savedProduction
//                = productionRepository.save(productionEntity);
//
//        // ── ÉTAPE 3 : Téléchargement des PDFs ────────────────────────
//        savedProduction.getCertificates().forEach(cert -> {
//            try {
//                byte[] pdfBytes = downloadPdf(cert.getDownloadLink());
//                cert.setPdfBytes(pdfBytes);        // Stocke le PDF en BLOB Oracle
//                certificateRepository.save(cert);  // UPDATE avec le PDF
//            } catch (Exception e) {
//                System.err.println("Erreur téléchargement PDF pour "
//                        + cert.getReference() + " : " + e.getMessage());
//            }
//        });
//
//        return apiResponse;
//    }
//
//    // ════════════════════════════════════════════════════════════════
//    // MÉTHODE 2 — Appelée par GET /api/v1/certificates
//    // ════════════════════════════════════════════════════════════════
//    /**
//     * Récupère toutes les productions sauvegardées en Oracle et les convertit
//     * en records ProductionPayloadResponse
//     */
//    @Transactional(readOnly = true)  // readOnly = pas d'écriture → optimisation Oracle
//    public List<ProductionPayloadResponse> getAllProductions() {
//
//        return productionRepository.findAll() // SELECT * FROM PRODUCTIONS
//                .stream()
//                .map(entity -> {
//                    // Convertit chaque entité Oracle → record réponse
//                    return mapper.entityToResponse(entity);
//                })
//                .toList();  // Java 16+ (sinon .collect(Collectors.toList()))
//    }
//
//    // ════════════════════════════════════════════════════════════════
//    // MÉTHODE 3 — Appelée par GET /api/v1/certificates/{id}
//    // ════════════════════════════════════════════════════════════════
//    /**
//     * Récupère une production par son ID Oracle Lance
//     * CertificateNotFoundException si introuvable → interceptée par
//     * GlobalExceptionHandler → 404
//     */
//    @Transactional(readOnly = true)
//    public ProductionPayloadResponse getById(Long id) {
//
//        ProductionPayload entity = productionRepository.findById(id)
//                .orElseThrow(() -> new CertificateNotFoundException(id));
//
//        return mapper.entityToResponse(entity);
//    }
//
//    // ════════════════════════════════════════════════════════════════
//    // MÉTHODE 4 — Appelée par GET /api/v1/certificates/{id}/download
//    // ════════════════════════════════════════════════════════════════
//    /**
//     * Récupère un PDF depuis Oracle (BLOB) et le renvoie en bytes Si le PDF
//     * n'existe pas encore → le télécharge à la demande
//     */
//    public byte[] getPdfBytes(Long certificateId) {
//
//        CertificatePlayLoad cert = certificateRepository.findById(certificateId)
//                .orElseThrow(() -> new CertificateNotFoundException(certificateId));
//
//        if (cert.getPdfBytes() == null) {
//            // PDF absent en base → téléchargement à la demande (lazy download)
//            byte[] pdfBytes = downloadPdf(cert.getDownloadLink());
//            cert.setPdfBytes(pdfBytes);
//            certificateRepository.save(cert);
//            return pdfBytes;
//        }
//
//        // PDF déjà en base → on retourne directement depuis Oracle BLOB
//        return cert.getPdfBytes();
//    }
//
//    // ════════════════════════════════════════════════════════════════
//    // MÉTHODES PRIVÉES
//    // ════════════════════════════════════════════════════════════════
//    /**
//     * Appelle l'API externe POST /productions Intercepte les erreurs HTTP 422 /
//     * 401 / 403 et les transforme en ExternalApiException
//     */
//    private ProductionPayloadResponse callExternalApi(InsuranceCertificateRequest request, String email) {
//
//        if(token_final==null){
//            try {
//               this.JwtLoginCertificate(email); 
//            } catch (Exception e) {
//                 ApiErrorPayloadResponse errorResponse = parseErrorBody(
//                    e.getLocalizedMessage()
//            );
//            }
//            
//        }
//        HttpHeaders headers = new HttpHeaders();
//        headers.setContentType(MediaType.APPLICATION_JSON);
//        headers.setBearerAuth(token_final);
//
//        HttpEntity<InsuranceCertificateRequest> httpEntity
//                = new HttpEntity<>(request, headers);
//
//        try {
//            ResponseEntity<ProductionPayloadResponse> response = restTemplate.exchange(
//                    externalApiUrl,
//                    HttpMethod.POST,
//                    httpEntity,
//                    ProductionPayloadResponse.class
//            );
//            // 3. Token expiré → relogin + réessai
//            if (response.getStatusCode().value() == 401) {
//                log.warn("Token expiré pour [{}], renouvellement...", externalApiUrl);
//                this.token_final = this.JwtLoginCertificate(email);
//                headers = new HttpHeaders();
//                headers.setContentType(MediaType.APPLICATION_JSON);
//                headers.setBearerAuth(token_final);
//                httpEntity= new HttpEntity<>(request, headers);
//               response = restTemplate.exchange(
//                    externalApiUrl,
//                    HttpMethod.POST,
//                    httpEntity,
//                    ProductionPayloadResponse.class
//            );
//            }
//
//            // 4. Toujours 401 → identifiants invalides
//            if (response.getStatusCode().value() == 401) {
//                throw new RuntimeException("Authentification échouée : identifiants invalides.");
//            }
//
//            // 5. Autres erreurs HTTP
//            if (response.getStatusCode().value()  != 200) {
//                throw new RuntimeException("Erreur HTTP " + response.getStatusCode().value() + " : " + response.getBody());
//            }
//
//          
//
//        } catch (HttpClientErrorException ex) {
//            // L'API externe a retourné 422 / 401 / 403
//            // On parse le corps JSON de l'erreur
//            ApiErrorPayloadResponse errorResponse = parseErrorBody(
//                    ex.getResponseBodyAsString()
//            );
//            // On lance notre exception métier → interceptée par GlobalExceptionHandler
//            throw new ExternalApiPayloadException(
//                    ex.getStatusCode().value(),
//                    errorResponse
//            );
//        } catch (Exception ex) {
//            System.getLogger(CertificateService.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
//        }
//        
//          return new ProductionPayloadResponse(0, email, null);
//    }
//
//    /**
//     * Télécharge un PDF depuis une URL distante Retourne les bytes bruts du
//     * fichier PDF
//     */
//    private byte[] downloadPdf(String downloadUrl) {
//
//        HttpHeaders headers = new HttpHeaders();
//        headers.setBearerAuth(token_final);
//        headers.setAccept(List.of(MediaType.APPLICATION_PDF));
//
//        HttpEntity<Void> httpEntity = new HttpEntity<>(headers);
//
//        ResponseEntity<byte[]> response = restTemplate.exchange(
//                downloadUrl,
//                HttpMethod.GET,
//                httpEntity,
//                byte[].class
//        );
//
//        return response.getBody();
//    }
//
//    /**
//     * Parse le corps JSON d'une erreur de l'API externe en record
//     * ApiErrorResponse Si le parsing échoue → retourne une erreur générique
//     */
//    private ApiErrorPayloadResponse parseErrorBody(String responseBody) {
//        try {
//            return objectMapper.readValue(responseBody, ApiErrorPayloadResponse.class);
//        } catch (Exception e) {
//            return new ApiErrorPayloadResponse(
//                    "Erreur inattendue de l'API externe",
//                    java.util.Map.of("general", List.of(responseBody))
//            );
//        }
//    }
//
//    /**
//     * Vérifie si un numéro de police existe en base Oracle Si oui → retourne
//     * toutes les infos pour pré-remplir le formulaire Si non → retourne
//     * exists=false
//     *
//     * @param policeNumber Le numéro de police saisi par l'utilisateur
//     * @return PoliceCheckResponse avec exists=true/false + données
//     */
//    public InsuranceCertificateRequest checkPolice(String policeNumber) {
//
//        String[] parts = policeNumber.split("-");
//        int codeinte = Integer.parseInt(parts[0]);  // 1017
//        long numeroPolice = Long.parseLong(parts[1]);    // 2130000100
//        short avenant = (parts.length == 3)
//                ? Short.parseShort(parts[2])
//                : 0;                         // 4 ou 0 par défaut
//
//        System.out.println("codeint      = " + codeinte);
//        System.out.println("numeroPolice = " + numeroPolice);
//        System.out.println("avenant      = " + avenant);
////      Police police=policeRepository.findByPoliceAndCodeAgent(codeint, numeroPolice, avenant)
////                .orElseThrow(() ->  new ApiErrorPayloadResponse( "Erreur inattendue de l'API externe",java.util.Map.of("general", List.of(responseBody))));
//        //  Police police = policeRepository.findByPoliceAndCodeAgent(codeinte, numeroPolice, avenant)
//        //  .orElseThrow(() -> new UserNotFoundException("Soucis avec le numero de police ..."));
//        List<ZenAttdigAsac> all_zenAttdigAsac = zenAttdigAsacRepository.findByNumeroPolice(policeNumber);
//        // Police introuvable → retourne exists=false
//
//        List<ProductionPayloadRequest> allProductionPayloadRequests = all_zenAttdigAsac.stream()
//                .map(ZenAttdigAsacMapper::toProductionPayloadRequest)
//                .toList();
////                
////        AttestationRisque attestationRisque = attestationRisqueRepository.findByPolice(codeinte, numeroPolice, avenant)
////                .orElseThrow(() -> new UserNotFoundException("Soucis avec l attestion risque non trouver ..."));
////        NatureDocument nd = natureDocumentRepository.findByNatudocu(attestationRisque.getNatudocu())
////                .orElseThrow(() -> new UserNotFoundException("Soucis avec l attestion risque non trouver ..."));
////        ProductionPayloadRequest productions = new ProductionPayloadRequest(nd.getLibnatdo().toUpperCase(),
////                63784,
////                "POL-2026-00123",
////                police.getDateeffe(),
////                police.getDateeche(),
////                // Customer
////                police.getCodeassu().getRaissoci(),
////                police.getCodeassu().getTeleassu(),
////                police.getCodeassu().getMailassu(),
////                police.getCodeassu().getAdreassu(),
////                "TSPM",//customer
////                // Insured
////                police.getCodeassu().getRaissoci(),
////                police.getCodeassu().getTeleassu(),
////                police.getCodeassu().getMailassu(),
////                police.getCodeassu().getAdreassu(),
////                // Vehicle ils s agit du risque
////                "LT-1234-AB",
////                "WVWZZZ3CZWE123456",
////                "TOYOTA",
////                "COROLLA",
////                "01",
////                "GV04",
////                "TV10",
////                "UV01",
////                "SEES",
////                5,
////                5,
////                "A",
////                // Driver
////                "Paul Kamga",
////                LocalDate.of(1990, 5, 20),
////                LocalDate.of(2018, 6, 1),
////                false, "");
//
//        InsuranceCertificateRequest request = new InsuranceCertificateRequest(
//              ""+codeinte, // office_code
//                "ZENITHE", // organization_code
//                "cima", // certificate_type
//                "api", // channel
//                allProductionPayloadRequests);
//
//        return request;
//
//    }
//
//    public String getNatureDocument(String code) {
//        return switch (code) {
//            case "J" ->
//                "JAUNE";
//            case "R" ->
//                "ROSE";
//            case "B" ->
//                "BLEU";
//            case "V" ->
//                "VERT";
//            default ->
//                throw new IllegalArgumentException("Code inconnu : " + code);
//        };
//    }
//
//}
