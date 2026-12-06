import { Component, OnInit, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';
import { TranslatePipe } from '@ngx-translate/core';
import { UserSession } from '../../../core/model/user-session';
import { AuthService } from '../../../core/auth/auth.service';
import { CertificateService } from '../../../core/services/certificate.service';
import { StockService } from '../../../core/services/stock.service';
import { CertificatePreviewComponent } from '../../certificates/certificate-preview/certificate-preview.component';
import { ProductionData } from '../../../core/model/ProductionData';
import { ApiResponse } from '../../../core/model/ApiResponse';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';

@Component({
  selector: 'app-dashboard-payload',
  standalone: true,
  imports: [CommonModule, RouterModule, CertificatePreviewComponent, TranslatePipe],
  templateUrl: './dashboard-payload.component.html',
  styleUrl: './dashboard-payload.component.css'
})
export class DashboardPayloadComponent implements OnInit, OnDestroy {
  stockVerified=false;
  stockUsed:number|null=null;
  private stockUpdates?:Subscription;

  session: UserSession | null = null;
  isLoading = true;

  // ── Dialog détail ───────────────────────────────────────────
  selectedProduction: ProductionData | null = null;
  showDetailModal    = false;

  // ── Prévisualisation / impression ───────────────────────────
  previewProduction: ApiResponse<ProductionData> | null = null;
  showPreview = false;
  previewReference: string | null = null;
  detailKind: 'cima' | 'rose' = 'cima';
  detailCertificates: any[] = [];
  documentError = '';

  certificatesFor(prod: ProductionData, kind: 'cima' | 'rose'): any[] {
    const parents = prod.certificates ?? [];
    return kind === 'cima' ? parents : parents.filter(c => c.child_certificate).map(c => ({
      ...c, ...c.child_certificate, certificate_variant: null, child_certificate: null
    }));
  }

  selectDetailKind(kind: 'cima' | 'rose'): void {
    this.detailKind = kind;
    this.detailCertificates = this.selectedProduction ? this.certificatesFor(this.selectedProduction, kind) : [];
  }

  stateLabel(cert: any): string {
    return typeof cert.state === 'string' ? cert.state : cert.state?.label || cert.state?.name || '—';
  }

  stateClass(cert: any): string {
    const state = (typeof cert.state === 'string' ? cert.state : cert.state?.name || '').toLowerCase();
    return ['active', 'issued', 'printed'].includes(state) ? 'badge-success'
      : ['suspended', 'pending'].includes(state) ? 'badge-warning'
      : state === 'cancelled' ? 'badge-danger' : 'badge-secondary';
  }

  // ── États téléchargement ────────────────────────────────────
  downloadingCertRef: string | null = null;
  downloadingProd    = false;

  stats = {
    totalProductions:  0,
    totalCertificates: 0,
    pdfDownloaded:     0,
    todayProductions:  0,
    stockRemaining:    0,
    stockPercent:      0,
    cimaCerts:         0,
    carteRoseCerts:    0,
    cimaIssued: 0,
    roseIssued: 0,
  };

  // Chaque élément est un ProductionData (déjà extrait de ApiResponse.data)
  recentProductions: ProductionData[] = [];

  constructor(
    private authService:        AuthService,
    private certificateService: CertificateService,
    private stockService:       StockService
  ) {}

  ngOnInit(): void {
    this.session = this.authService.currentUserValue;
    this.loadDashboardData();
    this.loadStockData();
    if(this.stockService.currentOffice$) this.stockUpdates=this.stockService.currentOffice$.subscribe(stock=>{
      if(!stock || stock.officeCode!==this.session?.agencyCode) {this.stockVerified=false;return;}
      this.stockVerified=stock.verified;
      this.stockUsed=stock.verified?stock.used:null;
      if(stock.verified) {
        this.stats.stockRemaining=stock.remaining??0;
        this.stats.cimaCerts=this.stats.stockRemaining;this.stats.carteRoseCerts=this.stats.stockRemaining;
        this.stats.stockPercent=stock.delivered ? Math.round(100*(stock.used??0)/stock.delivered) : 0;
      }
    });
  }

  ngOnDestroy():void {this.stockUpdates?.unsubscribe();}

  loadStockData(): void {
    const officeCode = this.session?.agencyCode;
    if (!officeCode) return;

    this.stockService.getStocksParBureau(officeCode).subscribe({
      next: (res) => {
        if(this.stockVerified) return;
        const stocks = res.data ?? [];
        const cima=stocks.filter(s=>s.certTypeCode?.toLowerCase()==='cima');
        const totalDisponible=cima.reduce((sum,s)=>sum+(s.quantiteDisponible??0),0);
        const totalConsomme=cima.reduce((sum,s)=>sum+(s.quantiteTotalConsommee??0),0);
        const totalApprovisionne=cima.reduce((sum,s)=>sum+(s.quantiteTotaleApprovisionnee??0),0);
        this.stats.cimaCerts=totalDisponible;
        this.stats.carteRoseCerts=totalDisponible;

        this.stats.stockRemaining = totalDisponible;
        this.stats.stockPercent = totalApprovisionne > 0
          ? Math.round((totalConsomme / totalApprovisionne) * 100)
          : 0;
      },
      error: () => { /* stock non disponible — garde les valeurs par défaut à 0 */ }
    });
  }

  loadDashboardData(): void {
    this.isLoading = true;

    this.certificateService.getAllProductions().subscribe({
      next: (responses) => {
        // Extraire ProductionData depuis chaque ApiResponse<ProductionData>
        const productions: ProductionData[] = responses
          .filter(r => r.data != null)
          .map(r => r.data);

        this.recentProductions = productions.slice(0, 8);

        this.stats.totalProductions  = productions.length;
        this.stats.cimaIssued = productions.reduce((sum,p) => sum + (p.certificates?.length ?? 0), 0);
        this.stats.roseIssued = productions.reduce((sum,p) => sum + this.certificatesFor(p,'rose').length, 0);
        this.stats.totalCertificates = this.stats.cimaIssued + this.stats.roseIssued;
        this.stats.pdfDownloaded = productions.reduce((sum,p) => sum +
          [...this.certificatesFor(p,'cima'), ...this.certificatesFor(p,'rose')].filter(c => c.download_link).length, 0);

        const todayStr = new Date().toLocaleDateString('fr-FR'); // "DD/MM/YYYY"
        this.stats.todayProductions = productions.filter(p =>
          p.formatted_created_at?.startsWith(todayStr)
        ).length;

        this.isLoading = false;
      },
      error: () => { this.isLoading = false; }
    });
  }

  // Retourne le nom de l'assuré depuis le premier certificat
  getInsuredName(prod: ProductionData): string {
    return prod.certificates?.[0]?.insured_name ?? '—';
  }

  // Retourne la plaque du premier certificat
  getLicencePlate(prod: ProductionData): string {
    return prod.certificates?.[0]?.licence_plate ?? '—';
  }

  openDetail(prod: ProductionData): void {
    this.selectedProduction = prod;
    this.selectDetailKind('cima');
    this.documentError = '';
    this.showDetailModal = true;
    document.body.classList.add('modal-open');
  }

  closeDetail(): void {
    this.showDetailModal = false;
    this.selectedProduction = null;
    document.body.classList.remove('modal-open');
  }

  /** Ouvre le composant preview — enveloppe ProductionData dans ApiResponse */
  openPreview(prod: ProductionData, reference: string | null = null): void {
    this.previewReference = reference;
    this.previewProduction = { status: 200, message: '', data: prod };
    this.showPreview = true;
  }

  closePreview(): void {
    this.showPreview = false;
    this.previewProduction = null;
    if (this.showDetailModal) document.body.classList.add('modal-open');
  }

  /** Alias any pour éviter les erreurs strict-template sur les champs non-optionnels */
  get prod(): any { return this.selectedProduction; }

  /** Télécharge un certificat individuel (image → PDF via pdf-lib) */
  async downloadCertByRef(cert: { download_link: string; reference: string }): Promise<void> {
    if (!cert?.download_link) return;
    this.downloadingCertRef = cert.reference;
    try {
      await this.certificateService.downloadSingleCertAsPdf(
        cert.download_link,
        cert.reference
      );
    } catch (err) {
      this.documentError = err instanceof Error ? err.message : 'Téléchargement impossible.';
    } finally {
      this.downloadingCertRef = null;
    }
  }

  /** Télécharge toutes les attestations de la production sélectionnée → 1 PDF fusionné */
  async downloadProductionById(prod: ProductionData, kind: 'cima' | 'rose' = this.detailKind): Promise<void> {
    const certs = this.certificatesFor(prod, kind).map(c => ({
      download_link: c.download_link,
      reference:     c.reference,
    }));
    if (!certs.length) return;

    this.downloadingProd = true;
    try {
      await this.certificateService.downloadProductionAsPdf(certs, kind + '-' + prod.reference);
    } catch (err) {
      this.documentError = err instanceof Error ? err.message : 'Téléchargement impossible.';
    } finally {
      this.downloadingProd = false;
    }
  }
}
