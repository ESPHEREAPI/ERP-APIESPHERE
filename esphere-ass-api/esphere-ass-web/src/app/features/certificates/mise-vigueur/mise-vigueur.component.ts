import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';
import { catchError, debounceTime, map, switchMap, takeUntil } from 'rxjs/operators';
import { CertificateService } from '../../../core/services/certificate.service';
import { CertificatePreviewComponent } from '../certificate-preview/certificate-preview.component';

@Component({ selector: 'app-mise-vigueur', standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, TranslatePipe, CertificatePreviewComponent],
  templateUrl: './mise-vigueur.component.html',
  styleUrls: ['../suspension/suspension.component.css', './mise-vigueur.component.css'] })
export class MiseVigueurComponent implements OnInit, OnDestroy {
  searchType: 'REFERENCE' | 'POLICE' | 'PLATE' = 'REFERENCE';
  searchValue=''; plateValue=''; resolvedReference='';
  previewCert: any=null; fleetCerts: any[]=[]; context: any=null;
  endsAt=''; netPremium=0; totalPremium=0; vat=0;
  isSearching=false; isLoadingInfo=false; isLoading=false; isConfirming=false;
  errorMsg=''; errorParams: any={}; fieldErrors: { key: string; detail: string }[]=[];
  success: any=null; historique: any[]=[]; histFilter=''; historyError=''; historyOnly=false;
  issuedPreview: any=null; showPreview=false; loadingPreview=false;
  private destroyed$=new Subject<void>(); private search$=new Subject<void>();
  private selection$=new Subject<{cert: any; version: number}>(); private version=0;
  constructor(private certService: CertificateService, private route: ActivatedRoute) {}
  ngOnInit(): void {
    this.historyOnly=this.route.snapshot.data['historyOnly']===true;
    this.search$.pipe(debounceTime(600), switchMap(() => this.runSearch()), takeUntil(this.destroyed$)).subscribe(result => {
      if (!result || result.version!==this.version) return;
      this.isSearching=false;
      if (result.error) { this.setError(result.error); return; }
      const list=result.list;
      if (!list.length) { this.errorMsg='REINSTATE.NOT_FOUND'; return; }
      if (list.length===1) this.selectCertificate(list[0]); else this.fleetCerts=list;
    });
    this.selection$.pipe(switchMap(({cert,version}) => this.certService.getReinstatementContext(cert.reference).pipe(
      map(context => ({context,version,reference:cert.reference,error:null as any})),
      catchError(error => of({context:null,version,reference:cert.reference,error}))
    )), takeUntil(this.destroyed$)).subscribe(result => {
      if (result.version!==this.version || result.reference!==this.resolvedReference) return;
      this.isLoadingInfo=false;
      if (result.error) { this.setError(result.error); return; }
      this.context=result.context;
      this.previewCert=result.context.certificate;
      this.endsAt=result.context.window?.minEndsAt || '';
      if (!result.context.allowed) { this.errorMsg=result.context.reasonKey; this.errorParams=result.context.params || {}; }
    });
    this.loadHistorique();
  }
  ngOnDestroy(): void { this.destroyed$.next(); this.destroyed$.complete(); }
  onSearchTypeChange(): void { this.searchValue=''; this.plateValue=''; this.onSearchInput(); }
  onSearchInput(): void {
    this.version++; this.previewCert=null; this.fleetCerts=[]; this.context=null; this.resolvedReference='';
    this.isLoadingInfo=false; this.isConfirming=false; this.endsAt=''; this.netPremium=0; this.totalPremium=0; this.vat=0;
    this.errorMsg=''; this.fieldErrors=[]; this.success=null;
    this.isSearching=this.searchValue.trim().length>=3; this.search$.next();
  }
  private runSearch() {
    const version=this.version; const value=this.searchValue.trim();
    if (value.length<3) return of(null);
    const source=this.searchType==='POLICE' && !this.plateValue.trim()
      ? this.certService.getFleetByPolice(value)
      : this.certService.searchCertificateInfo(this.searchType,value,this.plateValue.trim() || undefined).pipe(map(cert => [cert]));
    return source.pipe(map(list => ({list,version,error:null as any})), catchError(error => of({list:[],version,error})));
  }
  isSuspended(cert: any): boolean { return ['suspended','suspendu'].includes((cert?.stateName || '').toLowerCase()); }
  selectFromFleet(cert: any): void { if (this.isSuspended(cert)) this.selectCertificate(cert); }
  private selectCertificate(cert: any): void {
    this.previewCert=cert; this.resolvedReference=cert.reference; this.plateValue=cert.licencePlate || '';
    this.fleetCerts=[]; this.context=null; this.isLoadingInfo=true; this.errorMsg='';
    this.selection$.next({cert,version:this.version});
  }
  get canSubmit(): boolean {
    const window=this.context?.window;
    return !!this.context?.allowed && !!window && !!this.resolvedReference && !this.isSearching && !this.isLoadingInfo
      && !!this.endsAt && this.endsAt>=window.minEndsAt && this.endsAt<=window.maxEndsAt
      && [this.netPremium,this.totalPremium,this.vat].every(value => value!==null && (value as any)!=='' && Number.isFinite(Number(value)) && Number(value)>=0);
  }
  get dateLocked(): boolean { return this.context?.window?.minEndsAt===this.context?.window?.maxEndsAt; }
  openConfirm(): void { if (this.canSubmit && !this.isLoading) this.isConfirming=true; }
  cancelConfirm(): void { if (!this.isLoading) this.isConfirming=false; }
  confirm(): void {
    if (!this.isConfirming || !this.canSubmit || this.isLoading) return;
    this.isLoading=true; this.errorMsg=''; this.fieldErrors=[];
    this.certService.reinstateCertificate(this.resolvedReference, {
      ends_at:this.endsAt,net_premium:Number(this.netPremium),total_premium:Number(this.totalPremium),vat:Number(this.vat)
    }).pipe(takeUntil(this.destroyed$)).subscribe({
      next: result => { this.isLoading=false; this.isConfirming=false; this.success=result; this.context=null; this.loadHistorique(); },
      error: error => { this.isLoading=false; this.isConfirming=false; this.setError(error); }
    });
  }
  private setError(error: any): void {
    const value=error?.error || error;
    this.errorMsg=typeof value?.message==='string' && value.message.startsWith('REINSTATE.') ? value.message : 'REINSTATE.SEARCH_ERROR';
    this.errorParams=value?.params || {};
    this.fieldErrors=(Array.isArray(value?.details?.errors)?value.details.errors:[]).map((entry: any) => ({
      key: ({'/ends_at':'REINSTATE.ENDS_AT','/net_premium':'REINSTATE.NET_PREMIUM','/total_premium':'REINSTATE.TOTAL_PREMIUM','/vat':'REINSTATE.VAT'} as any)[entry.source?.pointer] || 'REINSTATE.FORM_TITLE',
      detail:entry.detail || ''
    }));
  }
  loadHistorique(): void {
    this.certService.getHistoriqueByOfficeAndType('MISE_VIGUEUR').pipe(takeUntil(this.destroyed$)).subscribe({
      next: rows => { this.historique=rows; this.historyError=''; }, error: () => this.historyError='REINSTATE.HISTORY_ERROR'
    });
  }
  get filteredHistorique(): any[] {
    const term=this.histFilter.trim().toLowerCase();
    return this.historique.filter(row => !term || [row.certificateReference,row.usernameExecutant,row.reponseApi].some(value => value?.toLowerCase().includes(term)));
  }
  openIssuedPreview(): void {
    if (!this.success?.local_production_id || this.loadingPreview) return;
    this.loadingPreview=true;
    this.certService.getById(this.success.local_production_id).pipe(takeUntil(this.destroyed$)).subscribe({
      next: production => { this.issuedPreview=production; this.showPreview=true; this.loadingPreview=false; },
      error: () => { this.loadingPreview=false; this.errorMsg='REINSTATE.PREVIEW_ERROR'; }
    });
  }
}
