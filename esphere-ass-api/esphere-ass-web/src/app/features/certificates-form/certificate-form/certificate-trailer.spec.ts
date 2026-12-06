import { StockService } from '../../../core/services/stock.service';
import { of, Subject, throwError } from 'rxjs';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';
import { CertificateFormComponent } from './certificate-form.component';
import { CertificateService } from '../../../core/services/certificate.service';
import { AuthService } from '../../../core/auth/auth.service';

describe('Informations remorque et permissions', () => {
  let fixture: ComponentFixture<CertificateFormComponent>;
  let component: CertificateFormComponent;
  let auth: any;
  const trailer = { trailer_licence_plate: 'REM-TEST', trailer_brand: 'Marque remorque', trailer_model: 'Modele remorque',
    trailer_chassis: 'CHASSIS-REMORQUE', trailer_first_registration_date: '2020-05-06', trailer_category: '03',
    trailer_genre: 'GV10', trailer_type: 'TV11', trailer_gross_weight: 8000, trailer_payload_capacity: 0 };
  beforeEach(async () => {
    auth = { currentUserValue: { agencyCode: 'TEST', canEdit: true } };
    await TestBed.configureTestingModule({ imports: [CertificateFormComponent],
      providers: [provideRouter([]), provideTranslateService(), {provide:StockService,useValue:{}}, { provide: CertificateService, useValue: { prepareCertificateRequest: (request: any) => of(request) } }, { provide: AuthService, useValue: auth }]
    }).compileComponents();
    fixture = TestBed.createComponent(CertificateFormComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });
  afterEach(() => fixture.destroy());
  function prefill(data: any) {
    (component as any).prefillForm({ rc: 1000, customer_type: 'TSPM', circulation_zone: 'A', ...data });
    (component as any).applyEditPermissions();
    fixture.detectChanges();
  }
  function displayFleet(canEdit:boolean) {
    auth.currentUserValue.canEdit=canEdit;
    component.viewMode='fleet';component.foundProductions=[{rc:1000,customer_type:'TSPM',licence_plate:'FLEET-TEST',
      vehicle_has_trailer:false,certificate_variant_code:'auto'}] as any;
    component.selectedIds=new Set([0]);component.expandedIndex=0;
    (component as any).applyEditPermissions();fixture.detectChanges();tick();fixture.detectChanges();
  }
  it('locks every fleet data field and the global variant in consultation mode while keeping selection available', fakeAsync(() => {
    displayFleet(false);
    const controls=Array.from(fixture.nativeElement.querySelectorAll('.fleet-detail-body input,.fleet-detail-body select,.fleet-detail-body textarea')) as HTMLInputElement[];
    expect(controls.length).toBeGreaterThan(25);expect(controls.every(control=>control.disabled)).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-testid="fleet-global-variant"]').disabled).toBeTrue();
    expect(component.productionForm.get('police_number')!.enabled).toBeTrue();
    expect(fixture.nativeElement.querySelector('tbody input[type="checkbox"]').disabled).toBeFalse();
    component.updateFleetField(0,'rc',{target:{value:'9999'}} as any);component.onFleetTrailerChange(0,true);
    expect(component.foundProductions[0].rc).toBe(1000);expect(component.foundProductions[0].vehicle_has_trailer).toBeFalse();
    (component as any).prepareFleetConfirm();expect(component.pendingRequest!.productions[0].rc).toBe(1000);
  }));
  it('allows fleet data edits when canEdit is granted', fakeAsync(() => {
    displayFleet(true);
    const controls=Array.from(fixture.nativeElement.querySelectorAll('.fleet-detail-body input,.fleet-detail-body select')) as HTMLInputElement[];
    expect(controls.length).toBeGreaterThan(25);expect(controls.every(control=>!control.disabled)).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-testid="fleet-global-variant"]').disabled).toBeFalse();
    component.onFleetTrailerChange(0,true);expect(component.foundProductions[0].vehicle_has_trailer).toBeTrue();
  }));
  function consultationTranslations() {
    const translate=TestBed.inject(TranslateService);
    translate.setTranslation('fr',{CERT_FORM:{FINANCE:{NOT_PROVIDED:'Non renseigné'}},COMMON:{YES:'Oui',NO:'Non'}},true);
    translate.setTranslation('en',{CERT_FORM:{FINANCE:{NOT_PROVIDED:'Not provided'}},COMMON:{YES:'Yes',NO:'No'}},true);
    translate.use('fr').subscribe();
    return translate;
  }
  it('presents mono values as information, retaining zero, translated booleans, dates and missing values', () => {
    consultationTranslations();auth.currentUserValue.canEdit=false;
    prefill({vehicle_has_trailer:true,...trailer,certificate_variant_code:'auto',customer_phone:null,customer_name:'<img src=x onerror=alert(1)>'});
    component.productionForm.get('rc')!.setValue(0);fixture.detectChanges();
    const root=fixture.nativeElement as HTMLElement;
    for(const control of Array.from(root.querySelectorAll<HTMLInputElement | HTMLSelectElement>('[appConsultationValue],input[formControlName],select[formControlName]'))) {
      if(control.getAttribute('formControlName')==='police_number' || control.type==='hidden') continue;
      expect(control.style.display).withContext(control.outerHTML).toBe('none');
    }
    const rc=root.querySelector('[formControlName="rc"]') as HTMLInputElement;
    expect(rc.nextElementSibling!.textContent).toBe('0');
    const phone=root.querySelector('[formControlName="customer_phone"]') as HTMLInputElement;
    expect(phone.nextElementSibling!.textContent).toBe('Non renseigné');
    const date=root.querySelector('#trailer-single-trailer_first_registration_date') as HTMLInputElement;
    expect(date.nextElementSibling!.textContent).toBe('06/05/2020');
    const variant=root.querySelector('[formControlName="certificate_variant_code"]') as HTMLSelectElement;
    expect(variant.nextElementSibling!.textContent).toBe(variant.selectedOptions[0].textContent!.trim());
    expect(root.querySelector('#hasTrailer')!.parentElement!.querySelector('.consultation-value')!.textContent).toBe('Oui');
    const name=root.querySelector('[formControlName="customer_name"]') as HTMLInputElement;
    expect(name.nextElementSibling!.textContent).toBe('<img src=x onerror=alert(1)>');
    expect(name.nextElementSibling!.querySelector('img')).toBeNull();
    expect((root.querySelector('#police_number') as HTMLInputElement).style.display).not.toBe('none');
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0].rc).toBe(0);
  });
  it('updates fleet information after loading another row and changing the language', fakeAsync(() => {
    const translate=consultationTranslations();displayFleet(false);
    const root=fixture.nativeElement as HTMLElement;
    expect(root.querySelectorAll('.fleet-detail-body .consultation-value').length).toBeGreaterThan(25);
    expect((root.querySelector('[data-testid="fleet-global-variant"]') as HTMLElement).style.display).toBe('none');
    const inputs=Array.from(root.querySelectorAll<HTMLInputElement>('.fleet-detail-body input[type="text"]'));
    const missing=inputs.find(input=>input.value==='')!;
    expect(missing.nextElementSibling!.textContent).toBe('Non renseigné');
    translate.use('en').subscribe();fixture.detectChanges();
    expect(missing.nextElementSibling!.textContent).toBe('Not provided');
    component.foundProductions[0].rc=23456;fixture.detectChanges();tick();fixture.detectChanges();
    const rc=root.querySelector('.fleet-detail-body input[type="number"]') as HTMLInputElement;
    expect(rc.nextElementSibling!.textContent).toBe('23,456');
    expect(root.querySelector('.consultation-switch .consultation-value')!.textContent).toBe('No');
  }));
  it('restores input fields when edit rights are enabled without altering values', fakeAsync(() => {
    consultationTranslations();displayFleet(false);
    auth.currentUserValue.canEdit=true;(component as any).applyEditPermissions();fixture.detectChanges();tick();fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.consultation-value').length).toBe(0);
    expect(fixture.nativeElement.querySelectorAll('.consultation-switch').length).toBe(0);
    const control=fixture.nativeElement.querySelector('.fleet-detail-body input[type="number"]') as HTMLInputElement;
    expect(control.style.display).not.toBe('none');expect(control.hasAttribute('aria-hidden')).toBeFalse();
    expect(control.disabled).toBeFalse();expect(control.value).toBe('1000');
    control.value='4321';control.dispatchEvent(new Event('input'));tick();
    expect(component.foundProductions[0].rc).toBe(4321);
  }));
  it('reprend les champs communs sans copier les caracteristiques physiques du tracteur', () => {
    prefill({ vehicle_has_trailer: true, vehicle_category: '03', vehicle_type: 'TV11',
      vehicle_genre: 'GV12', vehicle_gross_weight: 15000, vehicle_brand: 'TRACTEUR',
      vehicle_model: 'MODELE-TRACTEUR', vehicle_chassis: 'CHASSIS-TRACTEUR',
      vehicle_first_registration_date: '2006-03-09', payload_capacity: 5000 });
    const values = component.productionForm.getRawValue();
    expect(values.trailer_category).toBe('03');
    expect(values.trailer_type).toBe('TV11');
    expect(values.trailer_genre).toBe('GV08'); // Existing default, distinct from the tractor's GV12.
    for (const key of ['trailer_brand', 'trailer_model', 'trailer_chassis',
      'trailer_first_registration_date', 'trailer_payload_capacity', 'trailer_gross_weight']) {
      expect(values[key]).toBeNull();
    }
    expect((fixture.nativeElement.querySelector('#trailer-single-trailer_category') as HTMLInputElement).value).toBe('03');
  });
  it('conserve les valeurs propres deja fournies pour la remorque', () => {
    prefill({ vehicle_has_trailer: true, vehicle_category: '01', vehicle_type: 'TV10', ...trailer });
    expect(component.productionForm.get('trailer_category')!.value).toBe('03');
    expect(component.productionForm.get('trailer_type')!.value).toBe('TV11');
    expect(component.productionForm.get('trailer_genre')!.value).toBe('GV10');
    expect(component.productionForm.get('trailer_gross_weight')!.value).toBe(8000);
  });
  it('remplit les champs communs au cochage de la remorque', () => {
    prefill({ vehicle_has_trailer: false, vehicle_category: '03', vehicle_type: 'TV11' });
    component.productionForm.get('vehicle_has_trailer')!.setValue(true);
    expect(component.productionForm.get('trailer_category')!.value).toBe('03');
    expect(component.productionForm.get('trailer_type')!.value).toBe('TV11');
  });
  it('reprend les valeurs du tracteur propre a chaque ligne de flotte', () => {
    component.foundProductions = [
      { rc: 1000, vehicle_category: '03', vehicle_type: 'TV11' },
      { rc: 1000, vehicle_category: '01', vehicle_type: 'TV10' }
    ] as any;
    component.onFleetTrailerChange(0, true); component.onFleetTrailerChange(1, true);
    component.selectedIds = new Set([0, 1]);
    (component as any).prepareFleetConfirm();
    expect(component.pendingRequest!.productions[0].trailer_category).toBe('03');
    expect(component.pendingRequest!.productions[0].trailer_type).toBe('TV11');
    expect(component.pendingRequest!.productions[1].trailer_category).toBe('01');
    expect(component.pendingRequest!.productions[1].trailer_type).toBe('TV10');
  });
  it('masque le bloc tant que le vehicule ne possede pas de remorque', () => {
    expect(fixture.nativeElement.querySelector('[data-testid="trailer-details-single"]')).toBeNull();
    prefill({ vehicle_has_trailer: true, ...trailer });
    expect(fixture.nativeElement.querySelector('[data-testid="trailer-details-single"]')).not.toBeNull();
    component.productionForm.get('vehicle_has_trailer')!.setValue(false);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="trailer-details-single"]')).toBeNull();
  });
  it('affiche les valeurs ORASS et accepte la correction selon les droits', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    const input = fixture.nativeElement.querySelector('#trailer-single-trailer_chassis') as HTMLInputElement;
    expect(input.value).toBe('CHASSIS-REMORQUE');
    expect(input.disabled).toBeFalse();
    input.value = 'CHASSIS-CORRIGE'; input.dispatchEvent(new Event('input'));
    expect(component.productionForm.get('trailer_chassis')!.value).toBe('CHASSIS-CORRIGE');
  });
  it('verrouille les champs et conserve les valeurs dans la demande preparee', () => {
    auth.currentUserValue.canEdit = false;
    prefill({ vehicle_has_trailer: true, ...trailer });
    const input = fixture.nativeElement.querySelector('#trailer-single-trailer_chassis') as HTMLInputElement;
    expect(input.disabled).toBeTrue();
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(trailer));
    expect(component.productionForm.get('police_number')!.enabled).toBeTrue();
  });
  it('efface les donnees precedentes au chargement dune autre police', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    prefill({ vehicle_has_trailer: true });
    expect(component.productionForm.get('trailer_chassis')!.value).toBeNull();
    expect(component.productionForm.get('trailer_payload_capacity')!.value).toBeNull();
  });
  it('ne transmet pas les anciennes donnees lorsque la remorque est decochee', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    component.productionForm.get('vehicle_has_trailer')!.setValue(false);
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0].trailer_chassis).toBeNull();
    expect(component.pendingRequest!.productions[0].trailer_licence_plate).toBeNull();
  });
  it('conserve chaque remorque de la flotte et les zeros numeriques', () => {
    component.foundProductions = [
      { rc: 1000, vehicle_has_trailer: true, ...trailer },
      { rc: 1000, vehicle_has_trailer: true, ...trailer, trailer_chassis: 'AUTRE-CHASSIS', trailer_payload_capacity: 3000 }
    ] as any;
    component.selectedIds = new Set([0, 1]);
    (component as any).prepareFleetConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(trailer));
    expect(component.pendingRequest!.productions[1].trailer_chassis).toBe('AUTRE-CHASSIS');
    expect(component.pendingRequest!.productions[1].trailer_payload_capacity).toBe(3000);
  });
  it('affiche aussi le bloc de remorque dans la flotte en lecture seule', async () => {
    auth.currentUserValue.canEdit = false;
    component.viewMode = 'fleet'; component.expandedIndex = 0;
    component.foundProductions = [{ rc: 1000, licence_plate: 'TRACTEUR-TEST', vehicle_has_trailer: true, ...trailer }] as any;
    component.selectedIds = new Set([0]); fixture.detectChanges();
    await fixture.whenStable(); fixture.detectChanges();
    const block = fixture.nativeElement.querySelector('[data-testid="trailer-details-fleet"]') as HTMLElement;
    expect(block).not.toBeNull();
    expect((block.querySelector('#trailer-fleet-0-trailer_chassis') as HTMLInputElement).value).toBe('CHASSIS-REMORQUE');
    expect(block.querySelector('input')!.matches(':disabled')).toBeTrue();
  });
  it('bloque une RC remorque nulle ou negative et traduit selon la langue active', async () => {
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('fr', { CERT_FORM: { TRAILER_RC: { TITLE: 'RC', POSITIVE_REQUIRED: 'RC remorque positive requise' } } });
    translate.setTranslation('en', { CERT_FORM: { TRAILER_RC: { TITLE: 'RC', POSITIVE_REQUIRED: 'Positive trailer premium required' } } });
    prefill({ vehicle_has_trailer: true, ...trailer });
    for (const [lang, difference, expected] of [['fr', 0, 'RC remorque positive requise'], ['en', -100, 'Positive trailer premium required']] as const) {
      translate.use(lang).subscribe();
      (component as any).certificateService.quoteTrailerRc = () => of({ rc_total: 1000, rc_without_trailer: 1000 - difference, rc_trailer: difference, tariff_row: 176 });
      component.refreshTrailerRc(true);
      expect(component.pendingRequest).toBeNull();
      expect(component.showConfirmDialog).toBeFalse();
      expect(component.parsedErrors[0].message).toBe(expected);
    }
  });
  it('affiche la repartition et permet la confirmation pour une RC remorque positive', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    (component as any).certificateService.quoteTrailerRc = () => of({ rc_total: 361700, rc_without_trailer: 278229, rc_trailer: 83471, tariff_row: 176 });
    component.refreshTrailerRc(true); fixture.detectChanges();
    expect(component.showConfirmDialog).toBeTrue();
    expect(component.getTrailerRcQuote(-1)!.rc_trailer).toBe(83471);
    expect(fixture.nativeElement.querySelector('[data-testid="trailer-rc-quote"]')).not.toBeNull();
  });
  it('rejette un resultat devenu obsolete pendant le calcul', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    const result = new Subject<any>();
    (component as any).certificateService.quoteTrailerRc = () => result;
    component.refreshTrailerRc(true);
    component.productionForm.get('rc')!.setValue(999);
    result.next({ rc_total: 361700, rc_without_trailer: 278229, rc_trailer: 83471 }); result.complete();
    expect(component.showConfirmDialog).toBeFalse();
    expect(component.pendingRequest).toBeNull();
    expect(component.getTrailerRcQuote(-1)).toBeUndefined();
  });
  it('bloque la confirmation si le service de calcul echoue', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    (component as any).certificateService.quoteTrailerRc = () => throwError(() => ({ message: 'CERT_FORM.TRAILER_RC.TARIFF_NOT_FOUND' }));
    component.refreshTrailerRc(true);
    expect(component.pendingRequest).toBeNull();
    expect(component.showConfirmDialog).toBeFalse();
    expect(component.parsedErrors.length).toBe(1);
  });
  it('bloque toute la flotte et ouvre la ligne dont la RC remorque est nulle', () => {
    component.viewMode = 'fleet';
    component.foundProductions = [
      { rc: 361700, vehicle_has_trailer: true, ...trailer },
      { rc: 278229, vehicle_has_trailer: true, ...trailer }
    ] as any;
    component.selectedIds = new Set([0, 1]);
    (component as any).certificateService.quoteTrailerRc = (production: any) => of({
      rc_total: production.rc, rc_without_trailer: 278229, rc_trailer: production.rc - 278229, tariff_row: 176 });
    component.refreshTrailerRc(true);
    expect(component.showConfirmDialog).toBeFalse();
    expect(component.pendingRequest).toBeNull();
    expect(component.expandedIndex).toBe(1);
    expect(component.getTrailerRcQuote(0)!.rc_trailer).toBe(83471);
    expect(component.getTrailerRcQuote(1)!.rc_trailer).toBe(0);
  });
  it('affiche les deux lignes preparees dans le JSON de confirmation', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    (component as any).certificateService.prepareCertificateRequest = (request: any) => of({ ...request, productions: [
      { ...request.productions[0], rc: 278229, vehicle_has_trailer: false },
      { ...request.productions[0], rc: 83471, licence_plate: 'REM-TEST', vehicle_has_trailer: false }
    ] });
    (component as any).prepareSingleConfirm();
    const prepared = JSON.parse(component.confirmJsonString);
    expect(prepared.productions.length).toBe(2);
    expect(prepared.productions[0].rc).toBe(278229);
    expect(prepared.productions[1].rc).toBe(83471);
    expect(prepared.productions.every((p: any) => !p.vehicle_has_trailer)).toBeTrue();
    expect(component.pendingRequest!.productions[0].vehicle_has_trailer).toBeTrue();
  });
  it('conserve le JSON habituel et ne prepare pas de remorque pour un vehicule seul', () => {
    prefill({ vehicle_has_trailer: false });
    const prepare = jasmine.createSpy('prepare');
    (component as any).certificateService.prepareCertificateRequest = prepare;
    (component as any).prepareSingleConfirm();
    expect(prepare).not.toHaveBeenCalled();
    expect(JSON.parse(component.confirmJsonString).productions.length).toBe(1);
  });
  it('ne permet pas de confirmer lorsque la preparation des deux lignes echoue', () => {
    prefill({ vehicle_has_trailer: true, ...trailer });
    (component as any).certificateService.prepareCertificateRequest = () => throwError(() => ({ message: 'CERT_FORM.TRAILER_RC.DETAILS_REQUIRED' }));
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest).toBeNull();
    expect(component.showConfirmDialog).toBeFalse();
  });
});
