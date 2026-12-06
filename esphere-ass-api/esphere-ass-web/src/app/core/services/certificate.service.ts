import { ProductionRequest } from '../model/ProductionRequest';
// ╔══════════════════════════════════════════════════════════════╗
// ║  certificate.service.ts                                      ║
// ║  src/app/certificates/certificate.service.ts                 ║
// ║  Service Angular — Appels HTTP vers Spring Boot              ║
// ║  Utilisé par : Dashboard, Liste, Formulaire                  ║
// ╚══════════════════════════════════════════════════════════════╝
import { Injectable }                    from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, throwError }        from 'rxjs';
import { catchError }                    from 'rxjs/operators';
import { PDFDocument }                   from 'pdf-lib';
import { ProductionData } from '../model/ProductionData';
import { ApiResponse } from '../model/ApiResponse';
import { InsuranceCertificateRequest } from '../model/InsuranceCertificateRequest';
import { ValidationErrorResponse } from '../model/ValidationErrorResponse';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';



@Injectable({ providedIn: 'root' })
export class CertificateService {

  // URL backend Spring Boot
  //private readonly apiUrl = 'http://localhost:8080/api/v1/certificates';
    private readonly apiUrl = `${environment.apiUrl}/gateway-proxy/api/esphere-ass-microservice-admin/certificates`;

  constructor(private http: HttpClient,private authService:AuthService) {}

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 1 — POST /api/v1/certificates
  // Créer une production → Spring Boot → API eattestation.cm
  // Appelée par : CertificateFormComponent.onSubmit()
  // ════════════════════════════════════════════════════════════════
  quoteTrailerRc(production: ProductionRequest): Observable<{
    rc_total: number; rc_without_trailer: number; rc_trailer: number; tariff_row: number;
  }> {
    return this.http.post<any>(`${this.apiUrl}/trailer-rc/quote`, production)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  prepareCertificateRequest(request: InsuranceCertificateRequest): Observable<InsuranceCertificateRequest> {
    return this.http.post<InsuranceCertificateRequest>(`${this.apiUrl}/prepare`, request)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  createCertificate(request: InsuranceCertificateRequest): Observable<ApiResponse<ProductionData>> {
    console.log(request)
    const username=this.authService.getUserFromStorage()?.userapiasac;
    return this.http
      .post<ApiResponse<ProductionData>>(`${this.apiUrl}/${username}`, request)
      .pipe(
        catchError((err: HttpErrorResponse) => {
          // Spring Boot renvoie notre ValidationErrorResponse (422/401/403)
          const error: ValidationErrorResponse = err.error;
          return throwError(() => error);
        })
      );
  }

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 2 — GET /api/v1/certificatesa
  // Appelée par : DashboardComponent + CertificateListComponent
  // ════════════════════════════════════════════════════════════════
  getAllProductions(): Observable<ApiResponse<ProductionData>[]> {
     const codeagence=this.authService.getUserFromStorage()?.agencyCode;
    return this.http
      .get<ApiResponse<ProductionData>[]>(`${this.apiUrl}/all/${codeagence}`)
      .pipe(
        catchError((err: HttpErrorResponse) =>
          throwError(() => err.error || err)
        )
      );
  }

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 3 — GET /api/v1/certificates/{id}
  // Une production par ID Oracle
  // Appelée par : vue détail
  // ════════════════════════════════════════════════════════════════
  getById(id: number): Observable<ApiResponse<ProductionData>> {
    return this.http
      .get<ApiResponse<ProductionData>>(`${this.apiUrl}/${id}`)
      .pipe(
        catchError((err: HttpErrorResponse) =>
          throwError(() => err.error || err)
        )
      );
  }

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 4 — GET /api/v1/certificates/{id}/download
  // Télécharge le PDF stocké en BLOB Oracle
  // Appelée par : Dashboard + Liste + Modal
  // ════════════════════════════════════════════════════════════════
  downloadPdf(reference: string): Observable<Blob> {
     // ✅ Évite d'appeler /certificates/undefined/download
     console.log("reference",reference)
  if (!reference) {
    return throwError(() => new Error('ID certificat invalide'));
  }
    return this.http
      .get(`${this.apiUrl}/ref/${reference}/download`, {
        responseType: 'blob',                      // binaire PDF
        headers: { Accept: 'application/pdf, image/jpeg, image/png, application/json' }
      })
      .pipe(
        catchError((err: HttpErrorResponse) =>
          throwError(() => err.error || err)
        )
      );
  }

    downloadPdff(id: number): Observable<Blob> {
     // ✅ Évite d'appeler /certificates/undefined/download
  if (!id) {
    return throwError(() => new Error('ID certificat invalide'));
  }
    return this.http
      .get(`${this.apiUrl}/${id}/download`, {
        responseType: 'blob',                      // binaire PDF
        headers: { Accept: 'application/pdf, image/jpeg, image/png, application/json' }
      })
      .pipe(
        catchError((err: HttpErrorResponse) =>
          throwError(() => err.error || err)
        )
      );
  }

  // ════════════════════════════════════════════════════════════════
  // UTILITAIRE — Déclenche le téléchargement dans le navigateur
  // Usage : this.certificateService.triggerDownload(blob, 'cert.pdf')
  // ════════════════════════════════════════════════════════════════
  triggerDownload(blob: Blob, filename: string): void {
    const url  = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href     = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    window.URL.revokeObjectURL(url);   // libère la mémoire
  }

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 5 — Convertit UNE image attestation → PDF d'une page
  // Les attestations sont stockées en JPEG/PNG côté serveur.
  // pdf-lib les embed dans un vrai PDF téléchargeable.
  // ════════════════════════════════════════════════════════════════
  async downloadSingleCertAsPdf(downloadLink: string, reference: string): Promise<void> {
    const blob = await this.buildCertificatesPdf([{download_link: downloadLink, reference}]);
    this.triggerDownload(blob, 'attestation-' + reference + '.pdf');
  }

  // ════════════════════════════════════════════════════════════════
  // MÉTHODE 6 — Fusionne TOUTES les images d'une production → 1 PDF
  // ════════════════════════════════════════════════════════════════
  async buildCertificatesPdf(
    certs: { download_link: string; reference: string }[],
    onProgress: (completed: number) => void = () => {}
  ): Promise<Blob> {
    if (!certs.length) throw new Error('Aucun document dans ce groupe.');
    const pdf = await PDFDocument.create();
    let completed = 0;
    // Quatre téléchargements à la fois, ordre conservé et mémoire bornée par lot.
    for (let start = 0; start < certs.length; start += 4) {
      const batch = certs.slice(start, start + 4);
      const buffers = await Promise.all(batch.map(async cert => {
        try {
          const blob = await this.downloadPdf(cert.reference).toPromise();
          if (!blob) throw new Error('Document vide');
          return await blob.arrayBuffer();
        } catch {
          throw new Error('Document indisponible : ' + cert.reference + '. Le groupe complet n’a pas été généré ; réessayez.');
        }
      }));
      for (let i = 0; i < buffers.length; i++) {
        const buffer = buffers[i];
        const bytes = new Uint8Array(buffer);
        try {
          if (bytes[0] === 0x25 && bytes[1] === 0x50) {
            const source = await PDFDocument.load(buffer);
            const pages = await pdf.copyPages(source, source.getPageIndices());
            pages.forEach(page => pdf.addPage(page));
          } else {
            const image = bytes[0] === 0xFF && bytes[1] === 0xD8
              ? await pdf.embedJpg(buffer)
              : bytes[0] === 0x89 && bytes[1] === 0x50 ? await pdf.embedPng(buffer) : null;
            if (!image) throw new Error('Format inconnu');
            const { width, height } = image.scale(1);
            const page = pdf.addPage([width, height]);
            page.drawImage(image, { x: 0, y: 0, width, height });
          }
        } catch {
          throw new Error('Document illisible : ' + batch[i].reference + '. Aucun groupe incomplet ne sera imprimé.');
        }
        onProgress(++completed);
      }
    }
    return new Blob([await pdf.save()], { type: 'application/pdf' });
  }

  async downloadProductionAsPdf(
    certs: { download_link: string; reference: string }[], productionRef: string
  ): Promise<void> {
    const blob = await this.buildCertificatesPdf(certs);
    this.triggerDownload(blob, 'attestations-' + productionRef + '.pdf');
  }

  /* * Vérifie si un numéro de police existe en base Oracle.
   * Appelée automatiquement depuis le formulaire avec debounce 600ms.
   *
   * ✅ Police trouvée  → { exists: true,  ...données contrat/client/véhicule }
   * ❌ Police absente  → { exists: false, policeNumber: "POL-..." }
   *
   * Le composant utilise la réponse pour :
   *   - Pré-remplir tous les champs via patchValue() si exists=true
   *   - Afficher un dialog "introuvable" si exists=false
   *
   * @param policeNumber  Numéro de police saisi par l'utilisateur
   */
  // ════════════════════════════════════════════════════════════════
  // INFO CERTIFICAT PAR RÉFÉRENCE
  // ════════════════════════════════════════════════════════════════
  getCertificateInfo(reference: string): Observable<any> {
    return this.http.get<any>(`${this.apiUrl}/info/${encodeURIComponent(reference)}`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  /** Tous les certificats d'une police (flotte) */
  getFleetByPolice(policeNumber: string): Observable<any[]> {
    return this.http.get<any[]>(`${this.apiUrl}/fleet/${encodeURIComponent(policeNumber.trim())}`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  /** Recherche flexible : REFERENCE | POLICE (+ plate si flotte) | PLATE */
  searchCertificateInfo(type: 'REFERENCE' | 'POLICE' | 'PLATE', value: string, plate?: string): Observable<any> {
    let params = new HttpParams().set('type', type).set('value', value.trim());
    if (plate?.trim()) params = params.set('plate', plate.trim());
    return this.http.get<any>(`${this.apiUrl}/search`, { params })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  // ════════════════════════════════════════════════════════════════
  // MOTIFS PAR TYPE
  // ════════════════════════════════════════════════════════════════
  getMotifs(typeAction: 'SUSPENSION' | 'ANNULATION' | 'RESILIATION'): Observable<{code:string;typeAction:string;libelle:string}[]> {
    return this.http.get<{code:string;typeAction:string;libelle:string}[]>(`${this.apiUrl}/motifs/${typeAction}`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  // ════════════════════════════════════════════════════════════════
  // SUSPENSION
  // ════════════════════════════════════════════════════════════════
  getReinstatementContext(reference: string): Observable<any> {
    const username = this.authService.getUserFromStorage()?.userapiasac ?? '';
    return this.http.get<any>(`${this.apiUrl}/${encodeURIComponent(reference)}/reinstate/context`, { params: { username } })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  reinstateCertificate(reference: string, body: { ends_at: string; net_premium: number; total_premium: number; vat: number }): Observable<any> {
    const username = this.authService.getUserFromStorage()?.userapiasac ?? '';
    return this.http.post<any>(`${this.apiUrl}/${encodeURIComponent(reference)}/reinstate`, body, { params: { username } })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  suspendCertificate(reference: string, motifCode: string): Observable<any> {
    const username = this.authService.getUserFromStorage()?.userapiasac ?? '';
    return this.http.post<any>(`${this.apiUrl}/${reference}/suspend?username=${encodeURIComponent(username)}`,
      { motifCode })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  // ════════════════════════════════════════════════════════════════
  // ANNULATION
  // ════════════════════════════════════════════════════════════════
  cancelCertificate(reference: string, motifCode: string): Observable<any> {
    const username = this.authService.getUserFromStorage()?.userapiasac ?? '';
    return this.http.post<any>(`${this.apiUrl}/${reference}/cancel?username=${encodeURIComponent(username)}`,
      { motifCode })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  // ════════════════════════════════════════════════════════════════
  // RESILIATION
  // ════════════════════════════════════════════════════════════════
  resiliationCertificate(reference: string, motifCode: string): Observable<any> {
    const username = this.authService.getUserFromStorage()?.userapiasac ?? '';
    return this.http.post<any>(`${this.apiUrl}/${reference}/resiliation?username=${encodeURIComponent(username)}`,
      { motifCode })
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  // ════════════════════════════════════════════════════════════════
  // HISTORIQUE
  // ════════════════════════════════════════════════════════════════
  getHistoriqueByReference(reference: string): Observable<any[]> {
    return this.http.get<any[]>(`${this.apiUrl}/${reference}/historique`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  getHistoriqueByOffice(): Observable<any[]> {
    const officeCode = this.authService.getUserFromStorage()?.agencyCode ?? '';
    return this.http.get<any[]>(`${this.apiUrl}/historique/office/${officeCode}`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  getHistoriqueByOfficeAndType(typeAction: string): Observable<any[]> {
    const officeCode = this.authService.getUserFromStorage()?.agencyCode ?? '';
    return this.http.get<any[]>(`${this.apiUrl}/historique/office/${officeCode}/${typeAction}`)
      .pipe(catchError(err => throwError(() => err.error || err)));
  }

  checkPolice(policeNumber: string): Observable<InsuranceCertificateRequest> {
 
    // HttpParams encode proprement le paramètre dans l'URL
    // → GET /api/v1/police/check?number=POL-2026-00123
   const username=this.authService.getUserFromStorage()?.userapiasac;
    const params = new HttpParams()
      .set('police', policeNumber.trim().toUpperCase())
       .set('username', username ?? '');
 
    return this.http.get<InsuranceCertificateRequest>(
      `${this.apiUrl}/check`,
      { params }
    ).pipe(
      catchError(err => {
        // Erreur réseau → on propage pour que le composant gère l'état 'error'
        console.error('[CertificateService] checkPolice error:', err);
        return throwError(() => err.error || err);
      })
    );
  }
}
