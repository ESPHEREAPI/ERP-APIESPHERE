import {
  Component, Input, Output, EventEmitter,
  OnChanges, OnDestroy, SimpleChanges, HostListener
} from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { Subscription } from 'rxjs';
import { CommonModule }      from '@angular/common';
import { CertificateService } from '../../../core/services/certificate.service';
import { ApiResponse }        from '../../../core/model/ApiResponse';
import { ProductionData }     from '../../../core/model/ProductionData';
import { CertificateInfo }    from '../../../core/model/CertificateInfo';

@Component({
  selector: 'app-certificate-preview',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './certificate-preview.component.html',
  styleUrl: './certificate-preview.component.css'
})
export class CertificatePreviewComponent implements OnChanges, OnDestroy {

  @Input()  production: ApiResponse<ProductionData> | null = null;
  @Input()  visible     = false;
  @Input() initialReference: string | null = null;
  documentKind: 'cima' | 'rose' = 'cima';
  parentCertificates: CertificateInfo[] = [];
  roseCertificates: CertificateInfo[] = [];
  batchProgress = 0;
  batchError = '';
  pdfUrls: Record<string, SafeResourceUrl> = {};
  private requests = new Subscription();
  private loadingRefs = new Set<string>();
  private printUrls: string[] = [];
  get groupLabel(): string { return this.documentKind === 'cima' ? 'Attestations CIMA' : 'Cartes Roses'; }
  selectKind(kind: 'cima' | 'rose'): void {
    if (this.downloadingAll) return;
    this.documentKind = kind; this.activeIndex = 0; this.batchError = '';
  }
  stateLabel(cert: any): string { return typeof cert?.state === 'string' ? cert.state : cert?.state?.label || cert?.state?.name || '—'; }
  @Output() closeEvent  = new EventEmitter<void>();

  // Index du certificat affiché dans le carousel
  activeIndex = 0;

  // États chargement
  downloadingRef: string | null = null;
  downloadingAll = false;

  // Cache des URL d'images (fallback depuis backend si SSL échoue)
  imageUrls: Record<string, string> = {};
  imageErrors: Record<string, boolean> = {};
  fallbackUrls: Record<string, string> = {};

  get prod(): any { return this.production?.data; }

  get certs(): CertificateInfo[] {
    return this.documentKind === 'cima' ? this.parentCertificates : this.roseCertificates;
  }

  get activeCert(): CertificateInfo | null {
    return this.certs[this.activeIndex] ?? null;
  }

  constructor(private certificateService: CertificateService, private sanitizer: DomSanitizer) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (this.visible) {
      this.clearDocuments();
      this.parentCertificates = this.production?.data?.certificates ?? [];
      this.roseCertificates = this.parentCertificates.filter(c => c.child_certificate).map(c => {
        const child = c.child_certificate!;
        return { ...c, ...child, state: this.stateLabel(child), child_certificate: null };
      });
      this.documentKind = this.roseCertificates.some(c => c.reference === this.initialReference) ? 'rose' : 'cima';
      this.activeIndex = Math.max(0, this.certs.findIndex(c => c.reference === this.initialReference));
      this.batchError = '';
      document.body.classList.add('modal-open');
    } else {
      this.clearDocuments();
      document.body.classList.remove('modal-open');
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.visible) this.close();
  }

  close(): void {
    if (this.downloadingAll) return;
    document.body.classList.remove('modal-open');
    this.closeEvent.emit();
  }

  prev(): void {
    if (this.activeIndex > 0) this.activeIndex--;
  }

  next(): void {
    if (this.activeIndex < this.certs.length - 1) this.activeIndex++;
  }

  goTo(i: number): void {
    this.activeIndex = i;
  }

  // ── Impression d'UN certificat ───────────────────────────────────
  async printSingle(cert: CertificateInfo): Promise<void> {
    await this.printDocuments([cert]);
  }

  async printAll(): Promise<void> {
    await this.printDocuments([...this.certs]);
  }

  private async printDocuments(certs: CertificateInfo[]): Promise<void> {
    if (!certs.length || this.downloadingAll) return;
    const win = window.open('', '_blank');
    if (!win) { this.batchError = 'Autorisez l’ouverture de la fenêtre d’impression.'; return; }
    win.document.title = this.groupLabel;
    win.document.body.textContent = 'Préparation de tous les documents du groupe…';
    this.downloadingAll = true; this.batchProgress = 0; this.batchError = '';
    try {
      const blob = await this.certificateService.buildCertificatesPdf(certs,
        completed => { this.batchProgress = completed; });
      const url = URL.createObjectURL(blob);
      this.printUrls.push(url);
      // Un seul PDF contient tout le groupe, dans l'ordre de la flotte.
      if (!win.closed) win.location.href = url;
    } catch (error) {
      this.batchError = error instanceof Error ? error.message : 'Impression impossible.';
      if (!win.closed) win.document.body.textContent = this.batchError;
    } finally { this.downloadingAll = false; }
  }

  // ── Téléchargement PDF individuel ───────────────────────────────
  async downloadPdf(cert: CertificateInfo): Promise<void> {
    if (!cert.download_link) return;
    this.downloadingRef = cert.reference;
    this.batchError = '';
    try {
      await this.certificateService.downloadSingleCertAsPdf(cert.download_link, cert.reference);
    } catch (e) {
      this.batchError = e instanceof Error ? e.message : String(e);
      console.error(e);
    } finally {
      this.downloadingRef = null;
    }
  }

  // ── Téléchargement PDF fusionné ──────────────────────────────────
  async downloadAllPdf(): Promise<void> {
    if (!this.certs.length || this.downloadingAll) return;
    const certs = [...this.certs];
    this.downloadingAll = true; this.batchProgress = 0; this.batchError = '';
    try {
      const blob = await this.certificateService.buildCertificatesPdf(certs,
        completed => { this.batchProgress = completed; });
      this.certificateService.triggerDownload(blob, this.documentKind + '-' + this.prod.reference + '.pdf');
    } catch (error) {
      this.batchError = error instanceof Error ? error.message : 'Génération impossible.';
    } finally { this.downloadingAll = false; }
  }

  onImageError(ref: string): void {
    if (this.loadingRefs.has(ref) || this.pdfUrls[ref]) return;
    if (this.fallbackUrls[ref]) { this.imageErrors[ref] = true; return; }
    this.loadingRefs.add(ref);
    this.requests.add(this.certificateService.downloadPdf(ref).subscribe({
      next: blob => {
        this.loadingRefs.delete(ref);
        if (!['application/pdf', 'image/png', 'image/jpeg'].includes(blob.type)) {
          this.imageErrors[ref] = true; return;
        }
        this.fallbackUrls[ref] = URL.createObjectURL(blob);
        if (blob.type === 'application/pdf') {
          this.pdfUrls[ref] = this.sanitizer.bypassSecurityTrustResourceUrl(this.fallbackUrls[ref]);
        }
      },
      error: () => { this.loadingRefs.delete(ref); this.imageErrors[ref] = true; }
    }));
  }

  private clearDocuments(): void {
    this.requests.unsubscribe(); this.requests = new Subscription();
    Object.values(this.fallbackUrls).forEach(url => URL.revokeObjectURL(url));
    this.fallbackUrls = {}; this.pdfUrls = {}; this.imageErrors = {}; this.loadingRefs.clear();
  }
  ngOnDestroy(): void {
    this.clearDocuments();
    this.printUrls.forEach(url => URL.revokeObjectURL(url));
    document.body.classList.remove('modal-open');
  }

  getImageSrc(cert: CertificateInfo): string {
    return this.fallbackUrls[cert.reference] ?? cert.download_link;
  }
}
