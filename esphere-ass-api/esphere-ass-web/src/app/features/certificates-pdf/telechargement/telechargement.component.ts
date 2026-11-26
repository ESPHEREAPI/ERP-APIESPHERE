import { CommonModule } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { CertificateService } from '../../../core/services/certificate.service';
import { CertificateInfo } from '../../../core/model/CertificateInfo';
import { ApiResponse } from '../../../core/model/ApiResponse';
import { ProductionData } from '../../../core/model/ProductionData';
interface AppToast {
  message: string;
  type: 'success' | 'error' | 'info';
}

@Component({
  selector: 'app-telechargement',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, TranslatePipe],
  templateUrl: './telechargement.component.html',
  styleUrl: './telechargement.component.css'
})
export class TelechargementComponent implements OnInit {
 
  // ── Données ──────────────────────────────────────────────────
  productions:         ApiResponse<ProductionData>[] = [];
  filteredProductions: any[] = [];
  searchTerm          = '';
  isLoading           = true;
  downloadingAll      = false;
  downloadingCount    = 0;
  totalCertificates   = 0;
  toasts: AppToast[] = [];

 
  // ── État accordéon : openProductions[i] = true/false ─────────
  openProductions: boolean[] = [];
 
  // ── État téléchargement par cellule [prodIndex][certIndex] ───
  // Ex: downloadingMap['0-1'] = true → prod 0, cert 1 en cours
  downloadingMap: Record<string, boolean> = {};
 
  // ── Toasts ───────────────────────────────────────────────────
  //: Toast[] = [];
 
  constructor(private certificateService: CertificateService, private translate: TranslateService) {}
 
  ngOnInit(): void {
    this.loadData();
  }
 
  // ════════════════════════════════════════════════════════════
  // CHARGEMENT DES DONNÉES
  // ════════════════════════════════════════════════════════════
  loadData(): void {
    this.isLoading = true;
 
    this.certificateService.getAllProductions().subscribe({
      next: (data) => {
        this.productions = this.withAllDocuments(data);
        this.filteredProductions = this.productions;
        console.log(data);
 
        // Ouvre la première production par défaut
        this.openProductions = data.map((_: any, i: number) => i === 0);
 
        // Compte total des certificats
        this.totalCertificates = this.productions.reduce(
          (sum: number, p: any) =>
            sum + (p.data?.certificates?.length || 0), 0
        );
 
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        this.showToast(this.translate.instant('CERT_PDF.LOAD_ERROR'), 'error');
      }
    });
  }
 
  // ════════════════════════════════════════════════════════════
  // FILTRAGE / RECHERCHE
  // ════════════════════════════════════════════════════════════
  filterCertificates(): void {
    const term = this.searchTerm.toLowerCase().trim();
 
    if (!term) {
      this.filteredProductions = this.productions;
      return;
    }
 
    // Filtre les productions qui ont au moins un certificat correspondant
    this.filteredProductions = this.productions
      .map(prod => {
        const filteredCerts = prod.data?.certificates?.filter((cert: any) =>
          cert.reference?.toLowerCase().includes(term)       ||
          cert.insured_name?.toLowerCase().includes(term)    ||
          cert.licence_plate?.toLowerCase().includes(term)   ||
          cert.police_number?.toLowerCase().includes(term)
        );
 
        // Retourne la production avec seulement les certificats filtrés
        return {
          ...prod,
          data: { ...prod.data, certificates: filteredCerts }
        };
      })
      .filter(prod => prod.data?.certificates?.length > 0);
 
    // Ouvre tous les résultats si recherche active
    if (term) {
      this.openProductions = this.filteredProductions.map(() => true);
    }
  }
 
  // ════════════════════════════════════════════════════════════
  // ACCORDÉON
  // ════════════════════════════════════════════════════════════
  toggleProduction(index: number): void {
    this.openProductions[index] = !this.openProductions[index];
  }
 
  // ════════════════════════════════════════════════════════════
  // TÉLÉCHARGEMENTS
  // ════════════════════════════════════════════════════════════
 
  /** Ajoute les cartes roses sans modifier les réponses originales. */
  private withAllDocuments(productions: ApiResponse<ProductionData>[]): ApiResponse<ProductionData>[] {
    return productions.map(production => ({
      ...production,
      data: {
        ...production.data,
        certificates: (production.data?.certificates ?? []).flatMap(parent => {
          const documents = [{ ...parent, document_kind: 'cima' }];
          const child = parent.child_certificate;
          if (child?.reference) {
            documents.push({
              ...parent, ...child,
              starts_at: child.starts_at || parent.starts_at,
              ends_at: child.ends_at || parent.ends_at,
              state: typeof child.state === 'string' ? child.state : child.state?.label || child.state?.name || '',
              certificate_variant: null,
              child_certificate: null,
              document_kind: 'rose'
            });
          }
          return documents;
        })
      }
    }));
  }

  async downloadFromApi(cert: CertificateInfo, prodIndex: number, certIndex: number): Promise<void> {
    if (!cert?.reference || this.isDownloading(prodIndex, certIndex) || this.downloadingAll) return;
    const key = prodIndex + '-' + certIndex;
    this.downloadingMap[key] = true;
    this.downloadingCount++;
    try {
      const pdf = await this.certificateService.buildCertificatesPdf([cert]);
      this.certificateService.triggerDownload(pdf, cert.reference + '.pdf');
      this.showToast(this.translate.instant('CERT_PDF.DOWNLOAD_SUCCESS', { reference: cert.reference }), 'success');
    } catch {
      this.showToast(this.translate.instant('CERT_PDF.DOWNLOAD_ERROR', { reference: cert.reference }), 'error');
    } finally {
      this.downloadingMap[key] = false;
      this.downloadingCount = Math.max(0, this.downloadingCount - 1);
    }
  }

  async downloadProduction(prod: ApiResponse<ProductionData>, event: Event): Promise<void> {
    event.stopPropagation();
    await this.downloadDocuments(prod.data?.certificates ?? [], 'attestations-' + prod.data.reference + '.pdf');
  }

  async downloadAll(): Promise<void> {
    const documents = this.filteredProductions.flatMap(prod => prod.data?.certificates ?? []);
    await this.downloadDocuments(documents, 'attestations.pdf');
  }

  private async downloadDocuments(documents: CertificateInfo[], filename: string): Promise<void> {
    if (!documents.length || this.downloadingAll || this.downloadingCount > 0) return;
    this.downloadingAll = true;
    this.downloadingCount = documents.length;
    try {
      const pdf = await this.certificateService.buildCertificatesPdf(documents);
      this.certificateService.triggerDownload(pdf, filename);
      this.showToast(this.translate.instant('CERT_PDF.GROUP_SUCCESS', { count: documents.length }), 'success');
    } catch {
      this.showToast(this.translate.instant('CERT_PDF.GROUP_ERROR'), 'error');
    } finally {
      this.downloadingAll = false;
      this.downloadingCount = 0;
    }
  }

  // ════════════════════════════════════════════════════════════
  // UTILITAIRES
  // ════════════════════════════════════════════════════════════
 
  /**
   * Vérifie si un certificat est en cours de téléchargement
   */
  isDownloading(prodIndex: number, certIndex: number): boolean {
    return !!this.downloadingMap[`${prodIndex}-${certIndex}`];
  }
 
  /**
   * Affiche un toast et le supprime après 3 secondes
   */
  showToast(message: string, type: 'success' | 'error' | 'info'): void {
  const toast: AppToast = { message, type };
  this.toasts.push(toast);

  setTimeout(() => {
    this.toasts = this.toasts.filter(t => t !== toast);
  }, 3000);
}

}
