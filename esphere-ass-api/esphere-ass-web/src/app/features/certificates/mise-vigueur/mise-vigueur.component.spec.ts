import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { of, Subject, throwError } from 'rxjs';
import { MiseVigueurComponent } from './mise-vigueur.component';
import { CertificateService } from '../../../core/services/certificate.service';

describe('Reinstatement search, confirmation and permissions', () => {
  let fixture: ComponentFixture<MiseVigueurComponent>;
  let component: MiseVigueurComponent;
  let service: any;
  const cert={ reference:'SUSP-OLD',policeNumber:'POLICY',licencePlate:'PLATE',chassisNumber:'CHASSIS',
    insuredName:'INSURED',startsAt:'01/01/2026',endsAt:'31/12/2026',stateName:'suspended',stateLabel:'Suspendu',officeCode:'OFFICE-1' };
  const context={ certificate:cert,allowed:true,reasonKey:'',canEditPremiums:false,
    window:{ currentEndsAt:'2026-12-31',suspendedAt:'2026-07-01',suspensionDays:62,today:'2026-09-01',minEndsAt:'2026-12-31',maxEndsAt:'2027-02-16' } };
  beforeEach(async () => {
    service={ searchCertificateInfo:jasmine.createSpy().and.returnValue(of(cert)), getFleetByPolice:jasmine.createSpy().and.returnValue(of([cert])),
      getReinstatementContext:jasmine.createSpy().and.returnValue(of(context)), getHistoriqueByOfficeAndType:jasmine.createSpy().and.returnValue(of([])),
      reinstateCertificate:jasmine.createSpy().and.returnValue(of({ status:201,data:{ certificate:{ reference:'NEW' } } })), getById:jasmine.createSpy() };
    await TestBed.configureTestingModule({ imports:[MiseVigueurComponent],
      providers:[provideRouter([]),provideTranslateService(),{provide:CertificateService,useValue:service}]
    }).compileComponents();
    fixture=TestBed.createComponent(MiseVigueurComponent); component=fixture.componentInstance; fixture.detectChanges();
  });
  afterEach(() => fixture.destroy());
  function search(value='SUSP-OLD') { component.searchValue=value; component.onSearchInput(); tick(600); fixture.detectChanges(); tick(); fixture.detectChanges(); }
  it('debounces reference lookup and prefills only after the eligibility check', fakeAsync(() => {
    component.searchValue='SUSP-OLD'; component.onSearchInput(); tick(599);
    expect(service.searchCertificateInfo).not.toHaveBeenCalled(); tick(1); fixture.detectChanges(); tick(); fixture.detectChanges();
    expect(service.searchCertificateInfo).toHaveBeenCalledWith('REFERENCE','SUSP-OLD',undefined);
    expect(service.getReinstatementContext).toHaveBeenCalledWith('SUSP-OLD');
    expect(component.endsAt).toBe('2026-12-31'); expect(component.canSubmit).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-testid="reinstate-preview"]')).not.toBeNull();
    expect((fixture.nativeElement.querySelector('#reinstate-net') as HTMLInputElement).disabled).toBeTrue();
    expect(service.reinstateCertificate).not.toHaveBeenCalled();
  }));
  it('shows the recorded issuing office and producer with their ASAC identifiers', fakeAsync(() => {
    const issuer={...cert,officeCode:'OFFICE-1',officeName:'Issuing office',producerCode:'USER-1',producerName:'Original producer'};
    service.searchCertificateInfo.and.returnValue(of(issuer));
    service.getReinstatementContext.and.returnValue(of({...context,certificate:issuer})); search();
    const office=fixture.nativeElement.querySelector('[data-testid="reinstate-issuer-office"]').textContent;
    const producer=fixture.nativeElement.querySelector('[data-testid="reinstate-issuer-producer"]').textContent;
    expect(office).toContain('Issuing office'); expect(office).toContain('OFFICE-1');
    expect(producer).toContain('Original producer'); expect(producer).toContain('USER-1');
  }));
  it('keeps the office code and displays a translated fallback when producer data is absent', fakeAsync(() => {
    TestBed.inject(TranslateService).setTranslation('en',{REINSTATE:{NOT_PROVIDED:'Not provided'}});
    TestBed.inject(TranslateService).use('en').subscribe();
    service.getReinstatementContext.and.returnValue(of({...context,certificate:{...cert,officeCode:'OFFICE-1'}})); search();
    expect(fixture.nativeElement.querySelector('[data-testid="reinstate-issuer-office"]').textContent).toContain('OFFICE-1');
    expect(fixture.nativeElement.querySelector('[data-testid="reinstate-issuer-producer"]').textContent).toContain('Not provided');
  }));
  it('lists fleet results and blocks selection of a non-suspended certificate', fakeAsync(() => {
    const active={...cert,reference:'ACTIVE',stateName:'active'};
    service.getFleetByPolice.and.returnValue(of([active,cert])); component.searchType='POLICE'; search('POLICY');
    expect(component.fleetCerts.length).toBe(2); expect(service.getReinstatementContext).not.toHaveBeenCalled();
    component.selectFromFleet(active); expect(component.resolvedReference).toBe('');
    component.selectFromFleet(cert); expect(component.resolvedReference).toBe('SUSP-OLD'); expect(component.canSubmit).toBeTrue();
  }));
  it('supports policy with plate and plate-only lookup using the validated search service', fakeAsync(() => {
    component.searchType='POLICE'; component.plateValue='PLATE'; search('POLICY');
    expect(service.searchCertificateInfo).toHaveBeenCalledWith('POLICE','POLICY','PLATE');
    component.searchType='PLATE'; component.plateValue=''; search('PLATE');
    expect(service.searchCertificateInfo).toHaveBeenCalledWith('PLATE','PLATE',undefined);
  }));
  it('ignores stale lookup results even before the next debounce expires', fakeAsync(() => {
    const old=new Subject<any>(); service.searchCertificateInfo.and.returnValues(old,of({...cert,reference:'SUSP-NEW'}));
    service.getReinstatementContext.and.returnValue(of({...context,certificate:{...cert,reference:'SUSP-NEW'}}));
    search('SUSP-OLD'); component.searchValue='SUSP-NEW'; component.onSearchInput();
    old.next(cert); expect(component.previewCert).toBeNull(); tick(600);
    expect(component.resolvedReference).toBe('SUSP-NEW');
  }));
  it('ignores stale eligibility results after changing the search', fakeAsync(() => {
    const oldContext=new Subject<any>(); service.getReinstatementContext.and.returnValue(oldContext);
    search(); component.searchValue='OTHER'; component.onSearchInput(); oldContext.next(context);
    expect(component.context).toBeNull(); expect(component.canSubmit).toBeFalse(); tick(600);
  }));
  it('sends exactly the four documented fields only after confirmation and prevents double submit', fakeAsync(() => {
    search(); component.endsAt='2027-02-16'; component.openConfirm(); expect(service.reinstateCertificate).not.toHaveBeenCalled();
    const result=new Subject<any>(); service.reinstateCertificate.and.returnValue(result);
    component.confirm(); component.confirm();
    expect(service.reinstateCertificate).toHaveBeenCalledTimes(1);
    expect(service.reinstateCertificate).toHaveBeenCalledWith('SUSP-OLD',{ends_at:'2027-02-16',net_premium:0,total_premium:0,vat:0});
    result.next({status:201,data:{certificate:{reference:'NEW'}}}); result.complete();
    expect(component.success.data.certificate.reference).toBe('NEW'); expect(component.isConfirming).toBeFalse();
    expect(service.getHistoriqueByOfficeAndType).toHaveBeenCalledWith('MISE_VIGUEUR');
  }));
  it('blocks ineligible certificates, dates outside the range and negative amounts', fakeAsync(() => {
    service.getReinstatementContext.and.returnValue(of({...context,allowed:false,reasonKey:'REINSTATE.ANNUAL_REQUIRED',window:null})); search();
    expect(component.canSubmit).toBeFalse(); component.openConfirm(); expect(component.isConfirming).toBeFalse();
    service.getReinstatementContext.and.returnValue(of(context)); search(); component.endsAt='2027-02-17'; expect(component.canSubmit).toBeFalse();
    component.endsAt='2026-12-30'; expect(component.canSubmit).toBeFalse(); component.endsAt='2026-12-31'; component.vat=-1;
    expect(component.canSubmit).toBeFalse();
  }));
  it('locks the original expiry for suspensions of at most 28 days', fakeAsync(() => {
    service.getReinstatementContext.and.returnValue(of({...context,window:{...context.window,suspensionDays:28,maxEndsAt:'2026-12-31'}})); search();
    expect(component.dateLocked).toBeTrue();
    expect((fixture.nativeElement.querySelector('#reinstate-ends-at') as HTMLInputElement).disabled).toBeTrue();
  }));
  it('keeps field validation errors and does not pretend a failed operation succeeded', fakeAsync(() => {
    search(); service.reinstateCertificate.and.returnValue(throwError(() => ({message:'REINSTATE.ASAC_VALIDATION',details:{errors:[{detail:'Invalid expiry',source:{pointer:'/ends_at'}}]}})));
    component.openConfirm(); component.confirm(); expect(component.success).toBeNull();
    expect(component.errorMsg).toBe('REINSTATE.ASAC_VALIDATION'); expect(component.fieldErrors[0].key).toBe('REINSTATE.ENDS_AT');
    expect(component.previewCert.stateName).toBe('suspended');
  }));
  it('renders app-authored errors in the selected language', () => {
    const translate=TestBed.inject(TranslateService);
    translate.setTranslation('fr',{REINSTATE:{NOT_FOUND:'Attestation introuvable'}});
    translate.setTranslation('en',{REINSTATE:{NOT_FOUND:'Certificate not found'}});
    component.errorMsg='REINSTATE.NOT_FOUND'; translate.use('fr').subscribe(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Attestation introuvable');
    translate.use('en').subscribe(); fixture.detectChanges(); expect(fixture.nativeElement.textContent).toContain('Certificate not found');
  });
});
