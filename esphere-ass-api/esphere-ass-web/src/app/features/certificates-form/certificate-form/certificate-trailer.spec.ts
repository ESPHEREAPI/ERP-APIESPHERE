import { of, Subject, throwError } from 'rxjs';
import { ComponentFixture, TestBed } from '@angular/core/testing';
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
      providers: [provideRouter([]), provideTranslateService(), { provide: CertificateService, useValue: { prepareCertificateRequest: (request: any) => of(request) } }, { provide: AuthService, useValue: auth }]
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
  it('reprend les champs communs sans copier les caracteristiques physiques du tracteur', () => {
    prefill({ vehicle_has_trailer: true, vehicle_category: '03', vehicle_type: 'TV11',
      vehicle_genre: 'GV12', vehicle_gross_weight: 15000, vehicle_brand: 'TRACTEUR',
      vehicle_model: 'MODELE-TRACTEUR', vehicle_chassis: 'CHASSIS-TRACTEUR',
      vehicle_first_registration_date: '2006-03-09', payload_capacity: 5000 });
    const values = component.productionForm.getRawValue();
    expect(values.trailer_category).toBe('03');
    expect(values.trailer_type).toBe('TV11');
    for (const key of ['trailer_brand', 'trailer_model', 'trailer_chassis',
      'trailer_first_registration_date', 'trailer_payload_capacity', 'trailer_genre', 'trailer_gross_weight']) {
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
