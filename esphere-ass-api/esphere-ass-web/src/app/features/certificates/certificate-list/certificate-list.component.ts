import { Component, OnInit } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';
import { CertificateService } from '../../../core/services/certificate.service';
import { CertificatePreviewComponent } from '../certificate-preview/certificate-preview.component';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ApiResponse } from '../../../core/model/ApiResponse';
import { ProductionData } from '../../../core/model/ProductionData';

type DurationKind = 'annual' | 'short' | 'long' | 'unknown';
interface ContractDuration { kind: DurationKind; days: number | null; }
interface DurationGroup { kind: DurationKind; key: string; count: number; minDays: number | null; maxDays: number | null; }

@Component({
  selector: 'app-certificate-list',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, CertificatePreviewComponent, TranslatePipe],
  templateUrl: './certificate-list.component.html',
  styleUrl: './certificate-list.component.css'
})
export class CertificateListComponent  implements OnInit {
 
  productions:         any[] = [];
  filteredProductions: any[] = [];
  selectedProduction:  any   = null;
  isLoading    = true;
  showModal    = false;
  errorMessage = '';
  searchTerm   = '';
  durationFilter: DurationKind | '' = '';
  stateFilter  = '';   // '' | 'issued' | 'suspended' | 'cancelled' | 'terminated'

  // Pagination
  currentPage = 1;
  pageSize    = 10;
  totalPages  = 1;
  pages:      number[] = [];
 
  // Tri
  sortField = '';
  sortAsc   = true;

  // États téléchargement
  downloadingCertRef: string | null = null;
  downloadingProdRef: string | null = null;

  // Prévisualisation / impression
  previewProduction: any = null;
  showPreview = false;
  previewReference: string | null = null;
 
  constructor(private certificateService: CertificateService) {}
 
  ngOnInit(): void { this.loadProductions(); }
 
  loadProductions(): void {
    this.isLoading = true;
    this.certificateService.getAllProductions().subscribe({
      next: (data) => {
        this.productions         = data;
        this.filterProductions();
        this.isLoading = false;
      },
      error: () => {
        this.errorMessage = 'Erreur lors du chargement des productions.';
        this.isLoading    = false;
      }
    });
  }
 
  filterProductions(): void {
    const term = this.searchTerm.toLowerCase();
    this.filteredProductions = this.productions.filter(p => {
      // Filtre par état
      if (this.durationFilter && !this.getDurationGroups(p).some(group => group.kind === this.durationFilter)) return false;
      if (this.stateFilter) {
        const st = this.getProductionStatus(p);
        if (st.key !== 'STATUS_' + this.stateFilter.toUpperCase()) return false;
      }
      if (!term) return true;
      const policeMatch = (p.data?.certificates ?? []).some(
        (c: any) => c.police_number?.toLowerCase().includes(term)
      );
      return (
        p.data?.reference?.toLowerCase().includes(term) ||
        p.data?.office?.name?.toLowerCase().includes(term) ||
        p.data?.certificates?.[0]?.insured_name?.toLowerCase().includes(term) ||
        policeMatch
      );
    });
    this.currentPage = 1;
    this.calcPagination();
  }
 
  /** Calendar dates only: no local-time or DST arithmetic and no ambiguous Date.parse. */
  private contractDate(value: unknown): number | null {
    if (typeof value !== 'string') return null;
    const text = value.trim();
    const iso = /^(\d{4})-(\d{2})-(\d{2})(?:T.*)?$/.exec(text);
    const french = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(text);
    if (!iso && !french) return null;
    const year = Number(iso ? iso[1] : french![3]);
    const month = Number(iso ? iso[2] : french![2]);
    const day = Number(iso ? iso[3] : french![1]);
    if (year < 1000 || year > 9999) return null;
    const timestamp = Date.UTC(year, month - 1, day);
    const date = new Date(timestamp);
    return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day ? timestamp : null;
  }

  getContractDuration(cert: any): ContractDuration {
    const start = this.contractDate(cert?.starts_at ?? cert?.startsAt);
    const end = this.contractDate(cert?.ends_at ?? cert?.endsAt);
    if (start === null || end === null || end < start) return { kind: 'unknown', days: null };
    const date = new Date(start);
    const year = date.getUTCFullYear() + 1;
    const month = date.getUTCMonth();
    const day = Math.min(date.getUTCDate(), new Date(Date.UTC(year, month + 1, 0)).getUTCDate());
    const yearDays = (Date.UTC(year, month, day) - start) / 86400000;
    const days = (end - start) / 86400000 + 1;
    return { kind: days === yearDays ? 'annual' : days < yearDays ? 'short' : 'long', days };
  }

  getDurationGroups(prod: any): DurationGroup[] {
    const groups = new Map<DurationKind, DurationGroup>();
    for (const cert of prod?.data?.certificates ?? []) {
      const duration = this.getContractDuration(cert);
      let group = groups.get(duration.kind);
      if (!group) {
        group = { kind: duration.kind, key: 'CERT_LIST.DURATION.' + duration.kind.toUpperCase(),
          count: 0, minDays: null, maxDays: null };
        groups.set(duration.kind, group);
      }
      group.count++;
      if (duration.days !== null) {
        group.minDays = group.minDays === null ? duration.days : Math.min(group.minDays, duration.days);
        group.maxDays = group.maxDays === null ? duration.days : Math.max(group.maxDays, duration.days);
      }
    }
    if (!groups.size) return [{ kind: 'unknown', key: 'CERT_LIST.DURATION.UNKNOWN', count: 0, minDays: null, maxDays: null }];
    return (['annual', 'short', 'long', 'unknown'] as const).flatMap(kind => groups.has(kind) ? [groups.get(kind)!] : []);
  }

  sort(field: string): void {
    this.sortAsc   = this.sortField === field ? !this.sortAsc : true;
    this.sortField = field;
    this.filteredProductions.sort((a, b) => {
      const va = a.data?.[field] || (field === 'created_at' ? a.data?.createdAt : '') || '';
      const vb = b.data?.[field] || (field === 'created_at' ? b.data?.createdAt : '') || '';
      return this.sortAsc
        ? va.localeCompare(vb)
        : vb.localeCompare(va);
    });
  }
 
  calcPagination(): void {
    this.totalPages = Math.ceil(this.filteredProductions.length / this.pageSize);
    this.pages      = Array.from({ length: this.totalPages }, (_, i) => i + 1);
  }
 
  changePage(p: number): void {
    if (p >= 1 && p <= this.totalPages) this.currentPage = p;
  }
 
  viewDetails(prod: any): void {
    this.selectedProduction = prod;
    this.showModal          = true;
  }

  closeModal(): void {
    this.showModal          = false;
    this.selectedProduction = null;
  }

  openPreview(prod: any, reference: string | null = null): void {
    this.previewReference = reference;
    this.previewProduction = prod;
    this.showPreview       = true;
  }

  closePreview(): void {
    this.showPreview       = false;
    this.previewProduction = null;
  }

  private certState(cert: any): string {
    return ((cert.state?.name ?? cert.state) ?? '').toString().toLowerCase();
  }

  isCertActive(cert: any):      boolean { const s = this.certState(cert); return s === 'active' || s === 'issued' || s === ''; }
  isCertSuspended(cert: any):   boolean { return this.certState(cert) === 'suspended'; }
  isCertCancelled(cert: any):   boolean { return this.certState(cert) === 'cancelled'; }
  isCertTerminated(cert: any):  boolean { return this.certState(cert) === 'terminated'; }

  isCertReplaced(cert: any): boolean { return this.certState(cert) === 'replaced'; }

  getCertDotColor(cert: any): string {
    if (this.isCertReplaced(cert)) return '#6c757d';
    if (this.isCertSuspended(cert))  return '#f39c12';
    if (this.isCertCancelled(cert))  return '#e74c3c';
    if (this.isCertTerminated(cert)) return '#495057';
    return '#17a2b8';
  }

  /** Retourne le premier n° de police d'une production */
  getFirstPolice(prod: any): string {
    return prod.data?.certificates?.[0]?.police_number || '—';
  }

  /** Retourne tous les n° de police distincts (pour le tooltip) */
  getAllPolice(prod: any): string {
    const certs: any[] = prod.data?.certificates ?? [];
    return certs.map((c: any) => c.police_number).filter(Boolean).join(', ') || '—';
  }

  /**
   * Retourne le statut agrégé d'une production.
   * Priorité : TERMINATED > CANCELLED > SUSPENDED > ISSUED
   */
  getProductionStatus(prod: any): { key: string; badge: string; icon: string } {
    const states: string[] = (prod.data?.certificates ?? [])
      .map((c: any) => ((c.state?.name ?? c.state) ?? '').toString().toLowerCase());

    if (states.some(s => s === 'terminated' || s === 'resilie')) {
      return { key: 'STATUS_TERMINATED', badge: 'badge-dark',    icon: 'fa-ban' };
    }
    if (states.some(s => s === 'cancelled' || s === 'annule')) {
      return { key: 'STATUS_CANCELLED',  badge: 'badge-danger',  icon: 'fa-times-circle' };
    }
    if (states.some(s => s === 'suspended' || s === 'suspendu')) {
      return { key: 'STATUS_SUSPENDED',  badge: 'badge-warning', icon: 'fa-pause-circle' };
    }
    if (states.some(s => s === 'replaced')) return { key: 'STATUS_REPLACED', badge: 'badge-secondary', icon: 'fa-exchange-alt' };
    return     { key: 'STATUS_EDITED',   badge: 'badge-success', icon: 'fa-check-circle' };
  }
 
  /** Télécharge un seul certificat converti en PDF */
  async downloadSingleCert(cert: any): Promise<void> {
    if (!cert?.download_link) return;
    this.downloadingCertRef = cert.reference;
    try {
      await this.certificateService.downloadSingleCertAsPdf(
        cert.download_link,
        cert.reference
      );
    } catch (err) {
      console.error('Erreur téléchargement individuel :', err);
    } finally {
      this.downloadingCertRef = null;
    }
  }

  /** Télécharge toutes les attestations d'une production fusionnées en 1 PDF */
  async downloadAllCertificates(prod: ApiResponse<ProductionData>): Promise<void> {
    const certs = (prod?.data?.certificates ?? []).map((c: any) => ({
      download_link: c.download_link,
      reference:     c.reference,
    }));
    if (!certs.length) return;

    this.downloadingProdRef = prod?.data?.reference ?? 'production';
    try {
      await this.certificateService.downloadProductionAsPdf(
        certs,
        prod?.data?.reference ?? 'production'
      );
    } catch (err) {
      console.error('Erreur téléchargement production :', err);
    } finally {
      this.downloadingProdRef = null;
    }
  }
}
