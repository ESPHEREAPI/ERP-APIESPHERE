// ╔══════════════════════════════════════════════════════════════╗
// ║  certificate-form.component.ts  — Mono + Flotte             ║
// ╚══════════════════════════════════════════════════════════════╝
import { Component, OnInit, OnDestroy, ViewChild, ElementRef } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  FormBuilder, FormGroup,
  FormsModule,
  ReactiveFormsModule, Validators
} from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { Subject, EMPTY, forkJoin } from 'rxjs';
import {
  debounceTime,
  switchMap, takeUntil, catchError, map, timeout
} from 'rxjs/operators';
import { CertificateService } from '../../../core/services/certificate.service';
import { AuthService } from '../../../core/auth/auth.service';
import { StockService, OfficeStockControl } from '../../../core/services/stock.service';
import { ConsultationValueDirective } from './consultation-value.directive';
import { certificateUnits, allocateFleetStock } from './fleet-stock-selection';
import { STOCK_REFRESH_TIMEOUT_MS } from '../../../core/services/stock-monitor.service';
import { InsuranceCertificateRequest } from '../../../core/model/InsuranceCertificateRequest';
import { ProductionRequest } from '../../../core/model/ProductionRequest';
import { CertificatePreviewComponent } from '../../certificates/certificate-preview/certificate-preview.component';

type PoliceStatus = 'idle' | 'checking' | 'found' | 'not_found' | 'error';
type ViewMode = 'form' | 'fleet';

export interface ParsedError {
  field: string;
  message: string;
  icon: string;
}

@Component({
  selector: 'app-certificate-form',
  standalone: true,
  imports: [CommonModule, RouterModule, ReactiveFormsModule, FormsModule, TranslatePipe, CertificatePreviewComponent, ConsultationValueDirective],
  templateUrl: './certificate-form.component.html',
  styleUrl: './certificate-form.component.css'
})
export class CertificateFormComponent implements OnInit, OnDestroy {

  productionForm!: FormGroup;
  private rcAuditContext?: string;
  readonly financialFields = [
    { key: 'vignette', label: 'CERT_FORM.FINANCE.VIGNETTE' },
    { key: 'prime_nette', label: 'CERT_FORM.FINANCE.NET_PREMIUM' },
    { key: 'prime_total', label: 'CERT_FORM.FINANCE.TOTAL_PREMIUM' },
    { key: 'tva', label: 'CERT_FORM.FINANCE.VAT' },
    { key: 'carte_rose', label: 'CERT_FORM.FINANCE.PINK_CARD' },
    { key: 'fichier_central', label: 'CERT_FORM.FINANCE.CENTRAL_REGISTER' },
    { key: 'accessoires', label: 'CERT_FORM.FINANCE.ADDITIONAL_CHARGES' },
  ] as const;
  readonly trailerFields = [
    { key: 'trailer_licence_plate', label: 'CERT_FORM.TRAILER.PLATE', type: 'text' },
    { key: 'trailer_brand', label: 'CERT_FORM.TRAILER.BRAND', type: 'text' },
    { key: 'trailer_model', label: 'CERT_FORM.TRAILER.MODEL', type: 'text' },
    { key: 'trailer_chassis', label: 'CERT_FORM.TRAILER.CHASSIS', type: 'text' },
    { key: 'trailer_first_registration_date', label: 'CERT_FORM.TRAILER.FIRST_REG', type: 'date' },
    { key: 'trailer_category', label: 'CERT_FORM.TRAILER.CATEGORY', type: 'text' },
    { key: 'trailer_genre', label: 'CERT_FORM.TRAILER.GENRE', type: 'select' },
    { key: 'trailer_type', label: 'CERT_FORM.TRAILER.TYPE', type: 'text' },
    { key: 'trailer_gross_weight', label: 'CERT_FORM.TRAILER.GROSS_WEIGHT', type: 'number' },
    { key: 'trailer_payload_capacity', label: 'CERT_FORM.TRAILER.PAYLOAD', type: 'number' },
  ] as const;
  isSubmitting = false;
  errorResponse: any = null;
  successResponse: any = null;
  fieldErrors: Record<string, string[]> = {};
  parsedErrors: ParsedError[] = [];

  policeStatus: PoliceStatus = 'idle';
  policeChecked = '';
  showPoliceDialog = false;

  foundProductions: ProductionRequest[] = [];
  selectedIds: Set<number> = new Set();
  viewMode: ViewMode = 'form';
  fleetVariantCode = 'JAUNE';
  stockControl:OfficeStockControl|null=null;
  showPolicyStockDialog=false;
  private stockDialogElement:HTMLElement|null=null;
  private stockPreviousFocus:HTMLElement|null=null;
  @ViewChild('policyStockDialog') set policyStockDialog(element:ElementRef<HTMLElement>|undefined) {
    if(element) {
      this.stockPreviousFocus=document.activeElement as HTMLElement;
      this.stockDialogElement=element.nativeElement;this.stockDialogElement.focus();
    } else {
      this.stockDialogElement=null;this.stockPreviousFocus?.focus();this.stockPreviousFocus=null;
    }
  }
  closePolicyStockDialog():void {this.showPolicyStockDialog=false;}
  onStockDialogKeydown(event:KeyboardEvent):void {
    if(event.key==='Escape') {event.preventDefault();this.closePolicyStockDialog();return;}
    if(event.key!=='Tab' || !this.stockDialogElement) return;
    const buttons=Array.from(this.stockDialogElement.querySelectorAll<HTMLElement>('button:not([disabled]),a[href],input:not([disabled]),select:not([disabled]),[tabindex="0"]'));
    const first=buttons[0],last=buttons[buttons.length-1];
    if(!first) {event.preventDefault();return;}
    if(event.shiftKey && (document.activeElement===first || document.activeElement===this.stockDialogElement)) {event.preventDefault();last.focus();}
    else if(!event.shiftKey && (document.activeElement===last || document.activeElement===this.stockDialogElement)) {event.preventDefault();first.focus();}
  }

  stockChecking=false;
  stockCheckActivated=false;
  stockAllocationApplied=false;
  stockErrorKey='';
  stockExcludedIds=new Set<number>();
  private stockCheckVersion=0;
  private policeLoadVersion=0;

  private stockVehicle(index:number):ProductionRequest {
    return this.viewMode==='fleet'?this.foundProductions[index]:this.productionForm.getRawValue();
  }
  private stockRequestedIndices():number[] {
    return this.viewMode==='fleet'
      ? Array.from(new Set([...this.selectedIds,...this.stockExcludedIds])).filter(i=>!this.hasExistingCert(this.foundProductions[i]))
      : this.foundProductions.length && !this.monoExistingCert?[0]:[];
  }
  get stockRequestedUnits():number {return this.stockRequestedIndices().reduce((sum,i)=>sum+certificateUnits(this.stockVehicle(i)),0);}
  get stockExcludedUnits():number {return Array.from(this.stockExcludedIds).reduce((sum,i)=>sum+certificateUnits(this.stockVehicle(i)),0);}
  get stockSelectedUnits():number {
    return this.stockRequestedIndices().filter(i=>!this.stockExcludedIds.has(i)).reduce((sum,i)=>sum+certificateUnits(this.stockVehicle(i)),0);
  }
  get stockBlocksSubmission():boolean {
    return this.stockCheckActivated && (this.policeStatus!=='found' || this.stockChecking || !this.stockControl?.verified
      || this.stockSelectedUnits>(this.stockControl.remaining??0)
      || (this.viewMode==='fleet' && this.selectedIds.size===0)
      || (this.viewMode==='form' && (this.stockExcludedIds.has(0) || !!this.monoExistingCert)));
  }
  isStockExcluded(index:number):boolean {return this.stockExcludedIds.has(index);}
  private resetLoadedStock():void {
    this.showPolicyStockDialog=false;
    this.stockCheckVersion++;this.stockControl=null;this.stockChecking=false;this.stockCheckActivated=false;
    this.stockAllocationApplied=false;this.stockErrorKey='';this.stockExcludedIds.clear();
  }
  checkLoadedStock(refresh=false):void {
    if(this.stockChecking || this.policeStatus!=='found' || !this.foundProductions.length) return;
    const session=this.authService.currentUserValue;
    const username=session?.userapiasac,office=session?.agencyCode;
    this.stockCheckActivated=true;this.stockErrorKey='';
    this.cancelConfirm();this.trailerRcVersion++;this.calculatingTrailerRc=false;
    if(!username || !office) {this.stockErrorKey='STOCK_CHECK.FORBIDDEN';this.stockControl=null;this.showPolicyStockDialog=true;return;}
    const version=++this.stockCheckVersion;
    this.stockChecking=true;
    if(refresh) this.showPolicyStockDialog=true;
    const request=refresh?this.stockService.refreshCurrentOffice(username):this.stockService.checkCurrentOffice(username);
    forkJoin({stock:request,certificates:this.certificateService.getFleetByPolice(this.policeChecked)})
      .pipe(timeout({first:STOCK_REFRESH_TIMEOUT_MS}),takeUntil(this.destroy$)).subscribe({
        next:result=>{
          if(version!==this.stockCheckVersion) return;
          this.stockChecking=false;
          const control=result.stock?.data;
          if(!control || control.officeCode!==office || !control.verified || !Number.isInteger(control.remaining) || control.remaining! < 0) {
            this.stockControl=null;this.stockErrorKey=control?.reasonKey || 'STOCK_CHECK.UNAVAILABLE';this.showPolicyStockDialog=true;return;
          }
          if(!Array.isArray(result.certificates)) {this.stockControl=null;this.stockErrorKey='STOCK_SELECTION.CHECK_FAILED';this.showPolicyStockDialog=true;return;}
          const oldCandidates=this.stockRequestedIndices();
          const map=new Map<string,any>();
          for(const cert of result.certificates) {const key=this.normPlate(cert.licencePlate);if(key) map.set(key,cert);}
          this.existingCertsMap=map;
          const candidates=refresh?oldCandidates.filter(i=>!this.hasExistingCert(this.foundProductions[i]))
            : this.foundProductions.map((_,i)=>i).filter(i=>!this.hasExistingCert(this.foundProductions[i]));
          this.stockControl=control;
          this.stockExcludedIds.clear();this.selectedIds=new Set(candidates);
          if(refresh) {
            const vehicles=this.foundProductions.map((_,i)=>this.stockVehicle(i));
            const allocation=allocateFleetStock(vehicles,candidates,control.remaining!);
            this.selectedIds=allocation.selected;this.stockExcludedIds=allocation.excluded;this.stockAllocationApplied=true;
          }
          if(refresh || this.stockRequestedUnits>control.remaining!) this.showPolicyStockDialog=true;
          if(!this.stockBlocksSubmission) this.refreshTrailerRc();
        },
        error:()=>{
          if(version!==this.stockCheckVersion) return;
          this.stockChecking=false;this.stockControl=null;this.stockErrorKey='STOCK_SELECTION.CHECK_FAILED';this.showPolicyStockDialog=true;
        }
      });
  }


  showConfirmDialog = false;
  pendingRequest: InsuranceCertificateRequest | null = null;
  confirmJsonString = '';

  showZoneDialog = false;
  invalidZone = '';
  primeRcZero = false;
  calculatingTrailerRc = false;
  preparingCertificate = false;
  preparedCertificateCount = 0;
  private confirmationVersion = 0;
  private trailerRcVersion = 0;
  private trailerRcSnapshot = '';
  private trailerRcQuotes: Record<number, { rc_total: number; rc_without_trailer: number; rc_trailer: number; annual_tariff?: number; covered_days?: number; annual_days?: number }> = {};

  private trailerRcInputs(): { index: number; production: ProductionRequest }[] {
    return this.viewMode === 'fleet'
      ? Array.from(this.selectedIds).map(index => ({ index, production: this.foundProductions[index] }))
        .filter(row => row.production.vehicle_has_trailer)
      : this.productionForm.getRawValue().vehicle_has_trailer
        ? [{ index: -1, production: this.productionForm.getRawValue() }] : [];
  }

  getTrailerRcQuote(index: number) {
    return this.trailerRcSnapshot === JSON.stringify(this.trailerRcInputs()) ? this.trailerRcQuotes[index] : undefined;
  }

  refreshTrailerRc(continueSubmission = false): void {
    const rows = this.trailerRcInputs();
    const version = ++this.trailerRcVersion;
    const snapshot = JSON.stringify(rows);
    this.trailerRcQuotes = {};
    this.pendingRequest = null;
    this.showConfirmDialog = false;
    if (!rows.length) {
      this.calculatingTrailerRc = false;
      if (continueSubmission) this.viewMode === 'fleet' ? this.prepareFleetConfirm() : this.prepareSingleConfirm();
      return;
    }
    this.calculatingTrailerRc = true;
    forkJoin(rows.map(row => this.certificateService.quoteTrailerRc(row.production)))
      .pipe(takeUntil(this.destroy$)).subscribe({
        next: quotes => {
          if (version !== this.trailerRcVersion) return;
          this.calculatingTrailerRc = false;
          if (snapshot !== JSON.stringify(this.trailerRcInputs())) {
            this.showTrailerRcError({ message: 'CERT_FORM.TRAILER_RC.CHANGED' }); return;
          }
          this.trailerRcSnapshot = snapshot;
          quotes.forEach((quote, i) => this.trailerRcQuotes[rows[i].index] = quote);
          const invalid = quotes.findIndex(quote => quote.rc_trailer <= 0);
          if (invalid >= 0) {
            const quote = quotes[invalid];
            if (this.viewMode === 'fleet') this.expandedIndex = rows[invalid].index;
            this.showTrailerRcError({
              message: 'CERT_FORM.TRAILER_RC.POSITIVE_REQUIRED', params: {
                total: quote.rc_total, tractor: quote.rc_without_trailer, trailer: quote.rc_trailer
              }
            }); return;
          }
          this.parsedErrors = []; this.errorResponse = null;
          if (continueSubmission) this.viewMode === 'fleet' ? this.prepareFleetConfirm() : this.prepareSingleConfirm();
        },
        error: err => {
          if (version !== this.trailerRcVersion) return;
          this.calculatingTrailerRc = false;
          if (snapshot === JSON.stringify(this.trailerRcInputs())) this.showTrailerRcError(err);
        }
      });
  }

  private showTrailerRcError(err: any): void {
    const error = err?.error || err;
    const key = error?.message?.startsWith('CERT_FORM.TRAILER_RC.')
      ? error.message : 'CERT_FORM.TRAILER_RC.CALCULATION_FAILED';
    const params = { ...(error?.params || {}) };
    if (typeof params.fields === 'string') {
      params.fields = params.fields.split(',').map((name: string) => {
        const field = this.trailerFields.find(field => field.key === name.trim());
        return field ? this.translate.instant(field.label) : this.getFieldLabel(name.trim());
      }).join(', ');
    }
    this.errorResponse = error;
    this.parsedErrors = [{
      field: this.translate.instant('CERT_FORM.TRAILER_RC.TITLE'),
      message: this.translate.instant(key, params), icon: 'fa-coins'
    }];
    this.fieldErrors = {};
  }

  fleetDriverError = '';

  // ── Aperçu / impression / téléchargement depuis l'écran de succès ──
  showPreview = false;
  downloadingProdRef: string | null = null;

  openSuccessPreview(): void {
    this.showPreview = true;
  }

  closeSuccessPreview(): void {
    this.showPreview = false;
  }

  async downloadSuccessCertificates(): Promise<void> {
    const certs = (this.successResponse?.data?.certificates ?? []).map((c: any) => ({
      download_link: c.download_link,
      reference: c.reference,
    }));
    if (!certs.length) return;

    this.downloadingProdRef = this.successResponse?.data?.reference ?? 'production';
    try {
      await this.certificateService.downloadProductionAsPdf(
        certs,
        this.successResponse?.data?.reference ?? 'production'
      );
    } catch (err) {
      console.error('Erreur téléchargement production :', err);
    } finally {
      this.downloadingProdRef = null;
    }
  }

  private readonly VALID_ZONES = ['A', 'B'];

  readonly VEHICLE_CATEGORY_LABELS: Record<string, string> = {
    '01': 'Véhicule léger', '02': 'Utilitaire', '03': 'Poids lourd',
    '04': 'Moto', '05': 'Engin spécial', '06': 'Remorque', '07': 'Tracteur',
    '08': 'Cyclomoteur', '09': 'Autres',
  };

  readonly PROFESSION_LABELS: Record<string, string> = {
    'ST01': 'Fonctionnaire', 'ST02': 'Salarié du privé', 'ST03': 'Commerçant',
    'ST04': 'Agriculteur', 'ST05': 'Artisan', 'ST06': 'Professions libérales',
    'ST07': 'Étudiant', 'ST08': 'Retraité', 'ST09': 'Sans emploi',
    'ST10': 'Militaire / Police', 'ST11': 'Religieux', 'ST12': 'Autres',
  };

  getCategoryLabel(code: string): string {
    if (!code) return '';
    return this.VEHICLE_CATEGORY_LABELS[code] ? `${code} - ${this.VEHICLE_CATEGORY_LABELS[code]}` : code;
  }

  getProfessionLabel(code: string): string {
    if (!code) return '';
    return this.PROFESSION_LABELS[code] ? `${code} — ${this.PROFESSION_LABELS[code]}` : code;
  }

  expandedIndex: number | null = null;

  existingCertsMap: Map<string, any> = new Map();
  viewingExistingCert: any | null = null;

  private policeInput$ = new Subject<string>();
  private destroy$ = new Subject<void>();

  /** true si l'agent a la permission de modifier les champs du formulaire */
  get canEdit(): boolean {
    return this.authService.currentUserValue?.canEdit === true;
  }

  // ── Clés i18n pour chaque champ technique ────────────────────
  // Résolution via translate.instant('CERT_FORM.FIELD.' + field)
  private readonly FIELD_I18N_KEYS: Record<string, string> = {
    starts_at: 'CERT_FORM.FIELD.starts_at',
    ends_at: 'CERT_FORM.FIELD.ends_at',
    rc: 'CERT_FORM.FIELD.rc',
    police_number: 'CERT_FORM.FIELD.police_number',
    certificate_variant_code: 'CERT_FORM.FIELD.certificate_variant_code',
    customer_name: 'CERT_FORM.FIELD.customer_name',
    customer_phone: 'CERT_FORM.FIELD.customer_phone',
    customer_email: 'CERT_FORM.FIELD.customer_email',
    customer_type: 'CERT_FORM.FIELD.customer_type',
    insured_birthdate: 'CERT_FORM.FIELD.insured_birthdate',
    licence_plate: 'CERT_FORM.FIELD.licence_plate',
    vehicle_chassis: 'CERT_FORM.FIELD.vehicle_chassis',
    vehicle_brand: 'CERT_FORM.FIELD.vehicle_brand',
    vehicle_model: 'CERT_FORM.FIELD.vehicle_model',
    vehicle_category: 'CERT_FORM.FIELD.vehicle_category',
    vehicle_displacement: 'CERT_FORM.DISPLACEMENT',
    vehicle_gross_weight: 'CERT_FORM.FIELD.vehicle_gross_weight',
    nb_of_seats: 'CERT_FORM.FIELD.nb_of_seats',
    fiscal_power: 'CERT_FORM.FIELD.fiscal_power',
    circulation_zone: 'CERT_FORM.FIELD.circulation_zone',
    vehicle_first_registration_date: 'CERT_FORM.FIELD.vehicle_first_registration_date',
    trailer_licence_plate: 'CERT_FORM.FIELD.trailer_licence_plate',
    driver_name: 'CERT_FORM.FIELD.driver_name',
    driver_permis: 'CERT_FORM.FIELD.driver_permis',
    driver_permis_categorie: 'CERT_FORM.FIELD.driver_permis_categorie',
    driver_birthdate: 'CERT_FORM.FIELD.driver_birthdate',
    driver_licence_issued_at: 'CERT_FORM.FIELD.driver_licence_issued_at',
    taxpayer_number: 'CERT_FORM.FIELD.taxpayer_number',
    vehicle_energy: 'CERT_FORM.FIELD.vehicle_energy',
    vehicle_genre: 'CERT_FORM.FIELD.vehicle_genre',
    vehicule_usage: 'CERT_FORM.FIELD.vehicule_usage',
    vehicle_type: 'CERT_FORM.FIELD.vehicle_type',
    driver_licence_number: 'CERT_FORM.FIELD.driver_licence_number',
    driver_licence_category: 'CERT_FORM.FIELD.driver_licence_category',
  };

  /** Retourne le libellé traduit d'un champ technique */
  private getFieldLabel(field: string): string {
    const key = this.FIELD_I18N_KEYS[field];
    if (!key) return this.humanizeField(field);
    const translated = this.translate.instant(key);
    // Si la clé n'est pas encore chargée, translate.instant retourne la clé elle-même
    return translated === key ? this.humanizeField(field) : translated;
  }

  private readonly FIELD_ICONS: Record<string, string> = {
    starts_at: 'fa-calendar-alt',
    ends_at: 'fa-calendar-check',
    rc: 'fa-coins',
    police_number: 'fa-hashtag',
    certificate_variant_code: 'fa-tag',
    customer_name: 'fa-user',
    customer_phone: 'fa-phone',
    customer_email: 'fa-envelope',
    customer_type: 'fa-users',
    insured_birthdate: 'fa-birthday-cake',
    licence_plate: 'fa-id-card',
    vehicle_chassis: 'fa-barcode',
    vehicle_brand: 'fa-car',
    vehicle_model: 'fa-car-side',
    vehicle_category: 'fa-layer-group',
    vehicle_gross_weight: 'fa-weight-hanging',
    nb_of_seats: 'fa-chair',
    fiscal_power: 'fa-tachometer-alt',
    circulation_zone: 'fa-map-marker-alt',
    vehicle_first_registration_date: 'fa-calendar',
    driver_name: 'fa-id-badge',
    driver_permis: 'fa-id-card-alt',
  };

  constructor(
    private fb: FormBuilder,
    private certificateService: CertificateService,
    private authService: AuthService,
    private translate: TranslateService,
    private stockService: StockService
  ) { }

  ngOnInit(): void {
    this.initForm();
    this.setupPoliceCheck();
    this.applyEditPermissions();
    this.productionForm.get('customer_type')!.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => this.updateDriverValidators());
  }
  ngOnDestroy(): void { this.destroy$.next(); this.destroy$.complete(); }

  // ════════════════════════════════════════════════════════════
  // PARSEUR D'ERREURS — gère TOUS les formats de l'API
  // ════════════════════════════════════════════════════════════
  /**
   * Structure réelle reçue de l'API (screenshot) :
   * {
   *   general: {
   *     type:       "https://ppeatt-api.asac.cm/docs#...",
   *     title:      "Validation Error",
   *     status:     422,
   *     detail:     "The given data was invalid.",
   *     instance:   "/api/v1/productions",
   *     request_id: "32f0969...",
   *     errors: [
   *       { status: "422", title: "Validation Error",
   *         detail: "La date productions.0.starts_at ne peut pas être antérieure...",
   *         source: { pointer: "/productions/0/starts_at" } },
   *       { status: "422", title: "Validation Error",
   *         detail: "Le champ productions.0.vehicle_gross_weight doit être un entier.",
   *         source: { pointer: "/productions/0/vehicle_gross_weight" } },
   *       { status: "422", title: "Validation Error",
   *         detail: "Le montant de la prime RC (109091) ne correspond pas...",
   *         source: { pointer: "/productions/0/rc" } }
   *     ]
   *   }
   * }
   */
  private parseApiErrors(err: any): ParsedError[] {
    const results: ParsedError[] = [];

    // ══════════════════════════════════════════════════════════════
    // CAS 1 : errors.general est un tableau de strings JSON
    // Structure : { errors: { general: ["{ ...json... }"] } }
    // ══════════════════════════════════════════════════════════════
    const generalArray = err?.errors?.general;
    if (Array.isArray(generalArray) && generalArray.length > 0) {
      for (const rawItem of generalArray) {
        let parsed: any = null;

        if (typeof rawItem === 'string') {
          try { parsed = JSON.parse(rawItem); } catch { /* pas du JSON */ }
        } else if (typeof rawItem === 'object' && rawItem !== null) {
          parsed = rawItem;
        }

        if (parsed) {
          // Sous-tableau errors[] dans l'objet parsé
          if (Array.isArray(parsed.errors) && parsed.errors.length > 0) {
            for (const e of parsed.errors) {
              const pointer = (e?.source?.pointer ?? e?.pointer ?? '').toString();
              const field = this.pointerToField(pointer);
              const label = this.getFieldLabel(field);
              const msg = this.decodeMessage(e?.detail ?? e?.message ?? 'Erreur inconnue');
              results.push({
                field: label,
                message: msg,
                icon: this.FIELD_ICONS[field] ?? 'fa-exclamation-circle'
              });
            }
          }
          // Pas de sous-tableau : afficher le detail global
          else if (parsed.detail) {
            results.push({
              field: 'Erreur API',
              message: this.decodeMessage(parsed.detail),
              icon: 'fa-exclamation-triangle'
            });
          }
          // Afficher le title si pas de detail
          else if (parsed.title) {
            results.push({
              field: 'Erreur API',
              message: this.decodeMessage(parsed.title),
              icon: 'fa-exclamation-triangle'
            });
          }
        } else if (typeof rawItem === 'string') {
          // String brute non-JSON
          results.push({
            field: 'Général',
            message: rawItem,
            icon: 'fa-exclamation-triangle'
          });
        }
      }
      if (results.length) return results;
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 2 : errors.general est une string directe (pas un tableau)
    // Structure : { errors: { general: "message simple" } }
    // ══════════════════════════════════════════════════════════════
    const generalString = err?.errors?.general;
    if (typeof generalString === 'string') {
      let parsed: any = null;
      try { parsed = JSON.parse(generalString); } catch { /* pas du JSON */ }

      if (parsed) {
        if (Array.isArray(parsed.errors) && parsed.errors.length > 0) {
          for (const e of parsed.errors) {
            const pointer = (e?.source?.pointer ?? e?.pointer ?? '').toString();
            const field = this.pointerToField(pointer);
            const label = this.getFieldLabel(field);
            const msg = this.decodeMessage(e?.detail ?? e?.message ?? 'Erreur inconnue');
            results.push({
              field: label,
              message: msg,
              icon: this.FIELD_ICONS[field] ?? 'fa-exclamation-circle'
            });
          }
          return results;
        } else if (parsed.detail) {
          return [{ field: 'Erreur API', message: this.decodeMessage(parsed.detail), icon: 'fa-exclamation-triangle' }];
        }
      }
      // String simple non-JSON
      return [{ field: 'Général', message: generalString, icon: 'fa-exclamation-triangle' }];
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 3 : err.general direct (sans passer par err.errors)
    // Structure : { general: "..." } ou { general: {...} }
    // ══════════════════════════════════════════════════════════════
    let generalObj: any = null;
    if (err?.general !== undefined && err.general !== null) {
      if (typeof err.general === 'string') {
        try { generalObj = JSON.parse(err.general); } catch { /* pas du JSON */ }
        if (!generalObj) {
          return [{ field: 'Général', message: err.general, icon: 'fa-exclamation-triangle' }];
        }
      } else if (typeof err.general === 'object') {
        generalObj = err.general;
      }
    }

    if (generalObj?.errors && Array.isArray(generalObj.errors) && generalObj.errors.length > 0) {
      for (const e of generalObj.errors) {
        const pointer = (e?.source?.pointer ?? e?.pointer ?? '').toString();
        const field = this.pointerToField(pointer);
        const label = this.getFieldLabel(field);
        const msg = this.decodeMessage(e?.detail ?? e?.message ?? 'Erreur inconnue');
        results.push({
          field: label,
          message: msg,
          icon: this.FIELD_ICONS[field] ?? 'fa-exclamation-circle'
        });
      }
      return results;
    }

    if (generalObj?.detail) {
      return [{ field: 'Erreur API', message: this.decodeMessage(generalObj.detail), icon: 'fa-exclamation-triangle' }];
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 4 : errors est un objet clé → tableau de strings
    // Structure : { errors: { rc: ["message"], nom: ["message"] } }
    // ══════════════════════════════════════════════════════════════
    if (err?.errors && typeof err.errors === 'object' && !Array.isArray(err.errors)) {
      for (const [key, messages] of Object.entries(err.errors)) {
        if (key === 'general') continue; // déjà traité

        const field = key.replace(/^productions\.\d+\./, '');
        const label = this.getFieldLabel(field);
        const msgs = Array.isArray(messages) ? messages : [String(messages)];

        for (const msg of msgs) {
          // Chaque message peut lui-même être une string JSON
          let msgText = String(msg);
          try {
            const msgParsed = JSON.parse(msgText);
            msgText = msgParsed?.detail ?? msgParsed?.message ?? msgText;
          } catch { /* pas du JSON */ }

          results.push({
            field: label,
            message: this.decodeMessage(msgText),
            icon: this.FIELD_ICONS[field] ?? 'fa-exclamation-circle'
          });
        }
      }
      if (results.length) return results;
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 5 : errors est un tableau direct d'objets erreur
    // Structure : { errors: [{detail: "...", source: {pointer: "..."}}] }
    // ══════════════════════════════════════════════════════════════
    if (Array.isArray(err?.errors) && err.errors.length > 0) {
      for (const e of err.errors) {
        const pointer = (e?.source?.pointer ?? e?.pointer ?? '').toString();
        const field = this.pointerToField(pointer);
        const label = this.getFieldLabel(field);
        results.push({
          field: label,
          message: this.decodeMessage(e?.detail ?? e?.message ?? 'Erreur'),
          icon: this.FIELD_ICONS[field] ?? 'fa-exclamation-circle'
        });
      }
      return results;
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 6 : server error (tableau sous errors.server)
    // Structure : { errors: { server: ["message"] } }
    // ══════════════════════════════════════════════════════════════
    const serverErrors = err?.errors?.server;
    if (Array.isArray(serverErrors) && serverErrors.length > 0) {
      for (const msg of serverErrors) {
        results.push({
          field: 'Serveur',
          message: this.decodeMessage(String(msg)),
          icon: 'fa-server'
        });
      }
      return results;
    }

    // ══════════════════════════════════════════════════════════════
    // CAS 7 : Fallback — message simple
    // ══════════════════════════════════════════════════════════════
    const msg = err?.message ?? err?.detail ?? 'Une erreur inattendue s\'est produite.';
    return [{
      field: 'Général',
      message: this.decodeMessage(String(msg)),
      icon: 'fa-exclamation-triangle'
    }];
  }

  /** /productions/0/rc  →  rc */
  private pointerToField(pointer: string): string {
    if (!pointer) return '';
    const parts = pointer.replace(/\//g, '.').replace(/^\./, '').split('.');
    return parts[parts.length - 1] ?? '';
  }

  /** vehicle_gross_weight → Vehicle Gross Weight */
  private humanizeField(field: string): string {
    if (!field) return 'Champ inconnu';
    return field.replace(/_/g, ' ').replace(/\b\w/g, c => c.toUpperCase());
  }

  /** Décode les \uXXXX et tronque si trop long */
  private decodeMessage(raw: string): string {
    if (!raw) return 'Erreur inconnue';
    const decoded = raw.replace(/\\u([\dA-Fa-f]{4})/g,
      (_, code) => String.fromCharCode(parseInt(code, 16)));
    return decoded.length > 300 ? decoded.substring(0, 300) + '…' : decoded;
  }

  // ════════════════════════════════════════════════════════════
  // FORMULAIRE
  // ════════════════════════════════════════════════════════════
  initForm(): void {
    this.productionForm = this.fb.group({
      certificate_variant_code: ['', Validators.required],
      rc: ['', Validators.required],
      police_number: ['', Validators.required],
      starts_at: ['', Validators.required],
      ends_at: ['', Validators.required],
      customer_name: ['', Validators.required],
      customer_phone: ['', Validators.required],
      customer_email: ['', [Validators.required, Validators.email]],
      customer_postal_code: [''],
      customer_type: ['TSPM', Validators.required],
      taxpayer_number: ['', Validators.required],
      insured_birthdate: ['', Validators.required],
      insured_name: [''],
      insured_phone: [''],
      insured_email: [''],
      insured_postal_code: [''],
      licence_plate: ['', Validators.required],
      vehicle_chassis: ['', Validators.required],
      vehicle_brand: ['', Validators.required],
      vehicle_model: ['', Validators.required],
      vehicle_category: ['', Validators.required],
      vehicle_genre: ['GV04', Validators.required],
      vehicle_type: ['TV10', Validators.required],
      vehicule_usage: ['UV01', Validators.required],
      vehicle_energy: ['SEES', Validators.required],
      nb_of_seats: [null, Validators.required],
      fiscal_power: [null, Validators.required],
      circulation_zone: ['A', Validators.required],
      vehicle_first_registration_date: ['', Validators.required],
      vehicle_gross_weight: [''],
      vehicle_has_trailer: [false],
      // ...Object.fromEntries(this.trailerFields.map(field => [field.key,
      //  field.type === 'number' ? [null, Validators.min(0)] : ['']
      ...Object.fromEntries(this.trailerFields.map(field => [field.key,
      field.type === 'number' ? [null, Validators.min(0)]
        : field.key === 'trailer_genre' ? ['GV08']
          : ['']
      ])),
      //])),
      driver_name: [''],
      driver_birthdate: [''],
      driver_licence_issued_at: [''],
      driver_permis: [''],
      driver_permis_categorie: [''],
      driver_licence_number: [''],
      driver_licence_category: [''],
      vehicle_displacement: [null],
      payload_capacity: [null],
      civil_liability: [false],
      vehicle_dual_control: [false],
      vehicle_is_utility: [false],
      vehicle_engine_type: [false],
      insured_profession: [''],
      insured_profession_label: [''],
      vignette: [null],
      prime_nette: [null],
      prime_total: [null],
      tva: [null],
      code_exoneration: [null],
      carte_rose: [null],
      fichier_central: [null],
      accessoires: [null],
    });

    this.productionForm.get('vehicle_category')!.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe(category => {
        const control = this.productionForm.get('vehicle_displacement')!;
        control.setValidators(this.requiresDisplacement(category)
          ? [Validators.required, Validators.min(1)] : []);
        control.updateValueAndValidity({ emitEvent: false });
      });

    this.productionForm.get('vehicle_has_trailer')!.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe(hasTrailer => {
        if (hasTrailer) {
          const values = this.trailerValues(this.productionForm.getRawValue());
          this.productionForm.patchValue({
            trailer_category: values.trailer_category,
            trailer_type: values.trailer_type
          }, { emitEvent: false });
        }
      });

    this.productionForm.get('vehicle_gross_weight')!.valueChanges
      .pipe(takeUntil(this.destroy$))
      .subscribe(val => this.updatePayloadCapacityValidator(val));
  }

  requiresDisplacement(category: unknown): boolean {
    return Number(category) === 5;
  }

  isDisplacementMissing(production: ProductionRequest): boolean {
    return this.requiresDisplacement(production.vehicle_category)
      && !(Number(production.vehicle_displacement) >= 1);
  }

  private updatePayloadCapacityValidator(grossWeight: any): void {
    const ctrl = this.productionForm.get('payload_capacity')!;
    if (Number(grossWeight) > 3500) {
      ctrl.addValidators(Validators.required);
    } else {
      ctrl.removeValidators(Validators.required);
    }
    ctrl.updateValueAndValidity({ emitEvent: false });
  }

  /**
   * Désactive tous les champs sauf police_number quand canEdit === false.
   * À appeler après initForm() et après prefillForm() (patchValue réactive les controls).
   */
  private applyEditPermissions(): void {
    if (this.canEdit) {
      // Activer tous les champs
      Object.keys(this.productionForm.controls).forEach(key => {
        this.productionForm.get(key)?.enable({ emitEvent: false });
      });
      return;
    }
    // Désactiver tout sauf police_number
    Object.keys(this.productionForm.controls).forEach(key => {
      if (key === 'police_number') {
        this.productionForm.get(key)?.enable({ emitEvent: false });
      } else {
        this.productionForm.get(key)?.disable({ emitEvent: false });
      }
    });
  }

  // ════════════════════════════════════════════════════════════
  // VÉRIFICATION POLICE
  // ════════════════════════════════════════════════════════════
  policeSearchError = '';

  private setupPoliceCheck(): void {
    this.policeInput$.pipe(
      debounceTime(900),
      switchMap(policeNumber => {
        if (!policeNumber || policeNumber.trim().length < 10) { this.resetPoliceState(); return EMPTY; }
        this.policeSearchError = '';
        this.policeStatus = 'checking';
        this.policeChecked = policeNumber.trim();
        const version=this.policeLoadVersion;
        return this.certificateService.checkPolice(policeNumber.trim()).pipe(
          map(response=>({response,version})),
          catchError((error) => {
            if(version!==this.policeLoadVersion) return EMPTY;
            this.policeSearchError = error?.message || error?.error?.message || '';
            // L'erreur est absorbée ici — la pipe reste vivante pour les prochaines saisies
            this.policeStatus = 'error';
            this.showPoliceDialog = false;
            return EMPTY;
          })
        );
      }),
      takeUntil(this.destroy$)
    ).subscribe(({response,version}) => {
      if(version!==this.policeLoadVersion) return;
      this.rcAuditContext=response.rc_audit_context;
      console.log(response);
      const list = (response?.productions ?? []).map(production => ({
        ...production, ...this.trailerValues(production)
      }));
      if (list.length === 0) {
        this.policeStatus = 'not_found'; this.foundProductions = [];
        this.showPoliceDialog = true; this.viewMode = 'form'; return;
      }
      this.policeStatus = 'found'; this.foundProductions = list; this.showPoliceDialog = false;
      if (list.length === 1) {
        this.viewMode = 'form';
        this.prefillForm(list[0]);
        this.applyEditPermissions();
      } else {
        this.viewMode = 'fleet';
        this.selectedIds = new Set(list.map((_, i) => i));
      }
      this.checkLoadedStock();
    });
  }

  onPoliceNumberInput(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.rcAuditContext=undefined;
    this.policeLoadVersion++;
    this.resetLoadedStock();this.stockCheckActivated=this.foundProductions.length>0;
    this.cancelConfirm();
    if (!value || value.trim().length < 5) {
      this.resetPoliceState();
    } else {
      // Réinitialiser immédiatement l'état d'erreur dès que l'utilisateur modifie le champ
      this.policeStatus = 'idle';
    }
    this.policeInput$.next(value);
  }

  private resetPoliceState(): void {
    this.rcAuditContext=undefined;
    this.policeLoadVersion++;this.resetLoadedStock();
    this.policeStatus = 'idle'; this.showPoliceDialog = false;
    this.foundProductions = []; this.selectedIds = new Set(); this.viewMode = 'form';
    this.existingCertsMap.clear(); this.viewingExistingCert = null;
  }

  private normPlate(plate: string): string {
    return (plate || '').replace(/\s+/g, '').toUpperCase();
  }

  hasExistingCert(p: ProductionRequest): boolean {
    return this.existingCertsMap.has(this.normPlate(p.licence_plate));
  }

  getExistingCert(p: ProductionRequest): any {
    return this.existingCertsMap.get(this.normPlate(p.licence_plate));
  }

  get monoExistingCert(): any | null {
    if (this.viewMode !== 'form' || this.foundProductions.length !== 1) return null;
    return this.getExistingCert(this.foundProductions[0]) ?? null;
  }

  openExistingCertModal(p: ProductionRequest, event: Event): void {
    event.stopPropagation();
    this.viewingExistingCert = this.getExistingCert(p);
  }

  openMonoExistingCertModal(): void {
    this.viewingExistingCert = this.monoExistingCert;
  }

  closeExistingCertModal(): void { this.viewingExistingCert = null; }

  // ════════════════════════════════════════════════════════════
  // PRÉ-REMPLISSAGE
  // ════════════════════════════════════════════════════════════
  private prefillForm(data: ProductionRequest): void {
    this.fieldErrors = {};
    this.parsedErrors = [];
    this.productionForm.markAsUntouched();
    this.productionForm.markAsPristine();
    // ── Contrôle zone ────────────────────────────────────────────
    const zone = this.normalizeZone(data.circulation_zone);
    if (data.circulation_zone && !this.VALID_ZONES.includes(zone)) {
      this.showZoneDialog = true;
      this.invalidZone = data.circulation_zone;
      return; // ne pas charger le formulaire
    }

    // ── Contrôle Prime RC = 0 ────────────────────────────────────
    const rc = Number(data.rc ?? 0);
    if (rc === 0) { this.primeRcZero = true; }

    this.productionForm.patchValue({
      certificate_variant_code: data.certificate_variant_code || '',
      rc: data.rc || '',
      police_number: data.police_number || '',
      starts_at: data.starts_at || '',
      ends_at: data.ends_at || '',
      customer_name: data.customer_name || '',
      customer_phone: data.customer_phone || '',
      customer_email: data.customer_email || '',
      customer_postal_code: data.customer_postal_code || '',
      customer_type: data.customer_type || 'TSPM',
      taxpayer_number: data.taxpayer_number || '',
      insured_name: data.insured_name || '',
      insured_phone: data.insured_phone || '',
      insured_email: data.insured_email || '',
      insured_postal_code: data.insured_postal_code || '',
      insured_birthdate: data.insured_birthdate || '',
      licence_plate: data.licence_plate || '',
      vehicle_chassis: data.vehicle_chassis || '',
      vehicle_brand: data.vehicle_brand || '',
      vehicle_model: data.vehicle_model || '',
      vehicle_category: data.vehicle_category || '',
      vehicle_genre: data.vehicle_genre || 'GV04',
      vehicle_type: data.vehicle_type || 'TV10',
      vehicule_usage: data.vehicule_usage || 'UV01',
      vehicle_energy: data.vehicle_energy || 'SEES',
      vehicle_gross_weight: data.vehicle_gross_weight ?? 0,
      nb_of_seats: data.nb_of_seats ?? null,
      fiscal_power: data.fiscal_power ?? null,
      circulation_zone: zone || 'A',
      vehicle_has_trailer: data.vehicle_has_trailer || false,

      driver_name: data.driver_name || '',
      driver_birthdate: data.driver_birthdate || '',
      driver_licence_issued_at: data.driver_licence_issued_at || '',
      vehicle_first_registration_date: data.vehicle_first_registration_date || '',
      driver_permis_categorie: data.driver_permis_categorie || '',
      driver_permis: data.driver_permis || '',
      driver_licence_number: data.driver_permis || '',
      driver_licence_category: data.driver_permis_categorie || '',
      insured_code: data.insured_code || '',
      insured_profession: data.insured_profession || '',
      insured_profession_label: data.insured_profession_label || '',
      insured_city: data.insured_city || '',
      vehicle_displacement: data.vehicle_displacement != null ? Number(data.vehicle_displacement) : 0,
      payload_capacity: data.payload_capacity != null ? Number(data.payload_capacity) : 0,
      civil_liability: data.civil_liability ?? false,
      vehicle_dual_control: data.vehicle_dual_control ?? false,
      vehicle_is_utility: data.vehicle_is_utility ?? false,
      vehicle_engine_type: data.vehicle_engine_type ?? false,
      ...this.financialValues(data),
      ...this.trailerValues(data),
    });
    this.updatePayloadCapacityValidator(data.vehicle_gross_weight ?? 0);
  }

  // ════════════════════════════════════════════════════════════
  // SÉLECTION FLOTTE
  // ════════════════════════════════════════════════════════════
  toggleSelection(index: number): void {
    if (this.stockChecking || this.isStockExcluded(index) || this.hasExistingCert(this.foundProductions[index])) return;
    this.cancelConfirm();
    this.selectedIds.has(index) ? this.selectedIds.delete(index) : this.selectedIds.add(index);
  }
  toggleAll(event: Event): void {
    if(this.stockChecking) return;
    const checked = (event.target as HTMLInputElement).checked;
    if (checked) {
      this.selectedIds = new Set(
        this.foundProductions
          .map((p, i) => ({ p, i }))
          .filter(({ p, i }) => !this.hasExistingCert(p) && !this.isStockExcluded(i))
          .map(({ i }) => i)
      );
    } else {
      this.selectedIds = new Set();
    }
  }
  isSelected(index: number): boolean { return this.selectedIds.has(index); }
  get allSelected(): boolean {
    const selectable = this.foundProductions.filter((p,i) => !this.hasExistingCert(p) && !this.isStockExcluded(i));
    return selectable.length > 0 && this.selectedIds.size === selectable.length;
  }
  get selectedCount(): number { return this.selectedIds.size; }
  backToForm(): void { this.resetForm(); this.cancelConfirm(); }

  // ════════════════════════════════════════════════════════════
  // SOUMISSION
  // ════════════════════════════════════════════════════════════
  onSubmit(): void {
    if(this.stockBlocksSubmission) return;
    if (this.preparingCertificate || this.calculatingTrailerRc || this.isSubmitting) return;
    if (this.viewMode === 'fleet') {
      if (this.selectedIds.size === 0) { alert('Veuillez sélectionner au moins un véhicule.'); return; }
      const invalidIndex = Array.from(this.selectedIds)
        .find(index => this.isDisplacementMissing(this.foundProductions[index]));
      if (invalidIndex !== undefined) {
        this.expandedIndex = invalidIndex;
        return;
      }
      this.refreshTrailerRc(true); return;
    }
    this.productionForm.markAllAsTouched();
    if (this.productionForm.invalid) return;
    this.refreshTrailerRc(true);
  }

  private prepareSingleConfirm(): void {
    const session = this.authService.currentUserValue;
    // getRawValue() inclut les champs désactivés (cas canEdit=false)
    const form = this.productionForm.getRawValue();
    const request: InsuranceCertificateRequest = {
      rc_audit_context: this.rcAuditContext,
      office_code: session?.agencyCode || '0000',
      organization_code: session?.companyName || 'ZENITHE INSURANCE',
      certificate_type: 'cima',
      productions: [{
        ...form,
        ...this.financialValues(form),
        ...this.trailerValues(form, true),
        insured_name: form.insured_name || form.customer_name,
        insured_phone: form.insured_phone || form.customer_phone,
        insured_email: form.insured_email || form.customer_email,
        insured_postal_code: form.insured_postal_code || form.customer_postal_code,
        vehicle_gross_weight: form.vehicle_gross_weight != null ? Number(form.vehicle_gross_weight) : 0,
        vehicle_displacement: form.vehicle_displacement != null ? Number(form.vehicle_displacement) : 0,
        payload_capacity: form.payload_capacity != null ? Number(form.payload_capacity) : 0,
      }]
    };
    this.prepareConfirmation(request);
  }

  private normalizeZone(raw: string | undefined | null): string {
    return (raw ?? '').toString().trim().toUpperCase().replace('ZONE', '').replace(/\s/g, '');
  }

  private trailerValues(source: Partial<ProductionRequest>, activeOnly = false): Partial<ProductionRequest> {
    const values: Record<string, string | number | null> = {};
    const sharedFields = { trailer_category: 'vehicle_category', trailer_type: 'vehicle_type' } as const;
    for (const field of this.trailerFields) {
      let raw = source[field.key];
      if (field.key === 'trailer_genre' && (raw == null || String(raw).trim() === '')) {
        raw = 'GV08';
      }
      // Only category and type are shared; physical characteristics belong to the trailer.
      if (source.vehicle_has_trailer && (raw == null || String(raw).trim() === '')
        && field.key in sharedFields) {
        raw = source[sharedFields[field.key as keyof typeof sharedFields]];
      }
      if (activeOnly && !source.vehicle_has_trailer) raw = null;
      values[field.key] = field.type === 'number'
        ? (raw == null || String(raw).trim() === '' ? null : Number(raw))
        : (raw == null ? null : String(raw));
    }
    return values;
  }

  onFleetTrailerChange(index: number, hasTrailer: boolean): void {
    if(!this.canEdit) return;
    const production = this.foundProductions[index];
    production.vehicle_has_trailer = hasTrailer;
    if (hasTrailer) Object.assign(production, this.trailerValues(production));
  }

  private financialValues(source: Partial<ProductionRequest>): Partial<ProductionRequest> {
    const values: Record<string, number | string | null> = {};
    for (const { key } of this.financialFields) {
      const raw = source[key];
      // Preserve zero and distinguish an absent amount from a real zero.
      values[key] = raw == null || String(raw).trim() === '' ? null : Number(raw);
    }
    values['code_exoneration'] = source.code_exoneration ?? null;
    return values;
  }

  private prepareFleetConfirm(): void {
    const session = this.authService.currentUserValue;

    // ── Contrôle zone pour chaque véhicule sélectionné ──────────
    for (const i of this.selectedIds) {
      const prod = this.foundProductions[i];
      const zone = this.normalizeZone(prod.circulation_zone);
      if (prod.circulation_zone && !this.VALID_ZONES.includes(zone)) {
        this.showZoneDialog = true;
        this.invalidZone = prod.circulation_zone;
        return;
      }
    }

    // ── Contrôle conducteur pour Personne Physique ───────────────
    for (const i of this.selectedIds) {
      const prod = this.foundProductions[i];
      if (prod.customer_type === 'TSPP') {
        const driverOk = prod.driver_name && prod.driver_permis && prod.driver_permis_categorie && prod.driver_birthdate;
        if (!driverOk) {
          const msg = this.translate.instant('CERT_FORM.FLEET_DRIVER_REQUIRED_ERROR', { plate: prod.licence_plate || `#${i + 1}` });
          this.fleetDriverError = msg;
          window.scrollTo({ top: 0, behavior: 'smooth' });
          return;
        }
      }
    }

    // ── Contrôle Prime RC = 0 ────────────────────────────────────
    const hasZeroRc = Array.from(this.selectedIds).some(i => Number(this.foundProductions[i].rc ?? 0) === 0);
    if (hasZeroRc) { this.primeRcZero = true; }

    const productions: ProductionRequest[] = Array.from(this.selectedIds).map(i => ({
      ...this.foundProductions[i],
      ...this.financialValues(this.foundProductions[i]),
      ...this.trailerValues(this.foundProductions[i], true),
      certificate_variant_code: this.foundProductions[i].certificate_variant_code || this.fleetVariantCode,
      // ── Champs assuré : fallback sur client si vides ───────
      insured_name: this.foundProductions[i].insured_name || this.foundProductions[i].customer_name || '',
      insured_phone: this.foundProductions[i].insured_phone || this.foundProductions[i].customer_phone || '',
      insured_email: this.foundProductions[i].insured_email || this.foundProductions[i].customer_email || '',
      insured_postal_code: this.foundProductions[i].insured_postal_code || this.foundProductions[i].customer_postal_code || '',

      // ── Champs avec valeur par défaut si absents ───────────
      taxpayer_number: this.foundProductions[i].taxpayer_number || '',
      vehicle_gross_weight: this.foundProductions[i].vehicle_gross_weight || 0,
      vehicle_displacement: this.foundProductions[i].vehicle_displacement != null ? Number(this.foundProductions[i].vehicle_displacement) : 0,
      payload_capacity: this.foundProductions[i].payload_capacity != null ? Number(this.foundProductions[i].payload_capacity) : 0,
      vehicle_genre: this.foundProductions[i].vehicle_genre || 'GV04',
      vehicle_type: this.foundProductions[i].vehicle_type || 'TV10',
      vehicule_usage: this.foundProductions[i].vehicule_usage || 'UV01',
      vehicle_energy: this.foundProductions[i].vehicle_energy || 'SEES',
      circulation_zone: this.normalizeZone(this.foundProductions[i].circulation_zone) || 'A',
      customer_type: this.foundProductions[i].customer_type || 'TSPM',
    }));
    const request: InsuranceCertificateRequest = {
      rc_audit_context: this.rcAuditContext,
      office_code: session?.agencyCode || '0000',
      organization_code: session?.companyName || 'ZENITHE INSURANCE',
      certificate_type: 'cima',
      productions
    };
    this.prepareConfirmation(request);
  }

  private confirmationSnapshot(): string {
    return JSON.stringify(this.viewMode === 'fleet'
      ? Array.from(this.selectedIds).map(index => this.foundProductions[index])
      : this.productionForm.getRawValue());
  }

  private prepareConfirmation(request: InsuranceCertificateRequest): void {
    if (!request.productions.some(production => production.vehicle_has_trailer)) {
      this.pendingRequest = request;
      this.preparedCertificateCount = request.productions.length;
      this.confirmJsonString = JSON.stringify({ ...request, rc_audit_context: undefined }, null, 2);
      this.showConfirmDialog = true;
      return;
    }
    const version = ++this.confirmationVersion;
    const snapshot = this.confirmationSnapshot();
    this.pendingRequest = null;
    this.showConfirmDialog = false;
    this.preparingCertificate = true;
    this.certificateService.prepareCertificateRequest(request).pipe(takeUntil(this.destroy$)).subscribe({
      next: prepared => {
        if (version !== this.confirmationVersion) return;
        this.preparingCertificate = false;
        if (snapshot !== this.confirmationSnapshot()) {
          this.showTrailerRcError({ message: 'CERT_FORM.TRAILER_RC.CHANGED' }); return;
        }
        // Keep the source for server-side revalidation; the dialog shows the exact ASAC lines.
        this.pendingRequest = request;
        this.preparedCertificateCount = prepared.productions.length;
        this.confirmJsonString = JSON.stringify(prepared, null, 2);
        this.showConfirmDialog = true;
      },
      error: err => {
        if (version !== this.confirmationVersion) return;
        this.preparingCertificate = false;
        this.showTrailerRcError(err);
      }
    });
  }

  confirmSubmit(): void {
    if(this.stockBlocksSubmission) return;
    this.showConfirmDialog = false;
    if (this.pendingRequest) { this.sendRequest(this.pendingRequest); this.pendingRequest = null; }
  }

  cancelConfirm(): void {
    this.confirmationVersion++; this.preparingCertificate = false;
    this.showConfirmDialog = false; this.pendingRequest = null; this.confirmJsonString = '';
  }

  private sendRequest(request: InsuranceCertificateRequest): void {
    this.isSubmitting = true;
    this.clearMessages();

    this.certificateService.createCertificate(request).subscribe({
      next: (response: any) => {
        console.log('[COMPOSANT] next() appelé, réponse :', response); // ← ajouter
        this.isSubmitting = false;
        this.resetForm();               // ← reset en premier (efface successResponse)
        this.successResponse = response; // ← assigner APRÈS (sinon clearMessages l'écrase)
        window.scrollTo({ top: 0, behavior: 'smooth' });
      },
      error: (err: any) => {
        console.log('[COMPOSANT] error() appelé :', err);
        this.isSubmitting = false;
        this.errorResponse = err;

        // Clé i18n dans err.message quand le backend retourne {"status":4xx,"message":"STOCK.*","data":null}
        const backendKey: string | undefined = err?.message;
        if (backendKey && (backendKey.startsWith('STOCK.') || backendKey.startsWith('STOCK_CHECK.') || backendKey.startsWith('CERT_FORM.TRAILER_RC.'))) {
          const translated = this.translate.instant(backendKey, err?.params || {});
          this.parsedErrors = [{ field: 'stock', message: translated, icon: 'fa-box-open' }];
          this.fieldErrors = {};
        } else {
          this.fieldErrors = err?.errors && !Array.isArray(err.errors) ? err.errors : {};
          this.parsedErrors = this.parseApiErrors(err);
        }

        console.error('[CertificateForm] Erreur brute :', JSON.stringify(err, null, 2));
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    });
  }

  // ════════════════════════════════════════════════════════════
  // DIALOGS
  // ════════════════════════════════════════════════════════════
  closePoliceDialog(): void {
    this.showPoliceDialog = false; this.policeStatus = 'idle';
    this.productionForm.patchValue({ police_number: '' });
    setTimeout(() => document.getElementById('police_number')?.focus(), 150);
  }
  continueWithNewPolice(): void { this.showPoliceDialog = false; this.policeStatus = 'idle'; this.viewMode = 'form'; }

  // ════════════════════════════════════════════════════════════
  // UTILITAIRES
  // ════════════════════════════════════════════════════════════
  resetForm(): void { this.initForm(); this.applyEditPermissions(); this.clearMessages(); this.resetPoliceState(); }

  private clearMessages(): void {
    this.errorResponse = null; this.successResponse = null;
    this.trailerRcVersion++; this.calculatingTrailerRc = false; this.trailerRcQuotes = {};
    this.confirmationVersion++; this.preparingCertificate = false;
    this.fieldErrors = {}; this.parsedErrors = [];
  }

  dismissErrors(): void { this.errorResponse = null; this.parsedErrors = []; }

  isPhysique(): boolean { return this.productionForm.get('customer_type')?.value === 'TSPP'; }

  private readonly DRIVER_REQUIRED_FIELDS = ['driver_name', 'driver_birthdate', 'driver_permis', 'driver_permis_categorie', 'driver_licence_issued_at'];

  updateDriverValidators(): void {
    const isPhysique = this.isPhysique();
    for (const field of this.DRIVER_REQUIRED_FIELDS) {
      const ctrl = this.productionForm.get(field);
      if (!ctrl) continue;
      if (isPhysique) {
        ctrl.addValidators(Validators.required);
      } else {
        ctrl.removeValidators(Validators.required);
      }
      ctrl.updateValueAndValidity({ emitEvent: false });
    }
  }

  closeZoneDialog(): void { this.showZoneDialog = false; this.invalidZone = ''; }
  dismissPrimeRcWarning(): void { this.primeRcZero = false; }
  dismissFleetDriverError(): void { this.fleetDriverError = ''; }

  isInvalid(field: string): boolean {
    const c = this.productionForm.get(field);
    return (!!c && c.invalid && c.touched) || !!this.fieldErrors[`productions.0.${field}`];
  }

  getFieldError(field: string): string {
    return this.fieldErrors[`productions.0.${field}`]?.[0] || '';
  }

  hasFieldErrors(): boolean { return Object.keys(this.fieldErrors).length > 0; }
  getErrorKeys(): string[] { return Object.keys(this.fieldErrors); }
  getFirstError(k: string): string { return this.fieldErrors[k]?.[0] || ''; }

  getTotalRc(): number {
    return Array.from(this.selectedIds).reduce((s, i) => s + (this.foundProductions[i]?.rc || 0), 0);
  }

  toggleDetailPanel(index: number): void {
    this.expandedIndex = this.expandedIndex === index ? null : index;
  }

  getMissingCount(p: ProductionRequest): number {
    const req: (keyof ProductionRequest)[] = [
      'customer_name', 'customer_phone', 'customer_email', 'customer_type',
      'insured_birthdate', 'licence_plate', 'vehicle_chassis', 'vehicle_category',
      'vehicle_brand', 'vehicle_model', 'vehicle_first_registration_date',
      'nb_of_seats', 'fiscal_power'
    ];
    return req.filter(f => !p[f]).length + (this.isDisplacementMissing(p) ? 1 : 0);
  }

  isComplete(p: ProductionRequest): boolean { return this.getMissingCount(p) === 0; }

  updateFleetField(index: number, field: keyof ProductionRequest, event: Event): void {
    if(!this.canEdit) return;
    const value = (event.target as HTMLInputElement | HTMLSelectElement).value;
    this.foundProductions[index] = { ...this.foundProductions[index], [field]: value };
  }

  get completeCount(): number { return this.foundProductions.filter(p => this.isComplete(p)).length; }

  copyJsonToClipboard(): void { navigator.clipboard?.writeText(this.confirmJsonString).catch(() => { }); }
}
