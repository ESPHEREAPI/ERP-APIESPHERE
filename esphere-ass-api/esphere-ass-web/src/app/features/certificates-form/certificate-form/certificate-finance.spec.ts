import { of } from 'rxjs';
import { FormBuilder } from '@angular/forms';
import { CertificateFormComponent } from './certificate-form.component';

describe('Données financières des attestations', () => {
  let component: CertificateFormComponent;
  const finance = { vignette: 0, prime_nette: 12500, prime_total: 16000, tva: 2400,
    code_exoneration: '001', carte_rose: 500, fichier_central: 100, accessoires: 500 };
  beforeEach(() => {
    component = new CertificateFormComponent(new FormBuilder(), { prepareCertificateRequest: (request: any) => of(request) } as any,
      { currentUserValue: { agencyCode: 'BD1000', canEdit: true } } as any, {} as any, {} as any);
    component.initForm();
  });
  afterEach(() => component.ngOnDestroy());

  it('conserves the server audit context through RC corrections and source fleet selection',()=>{
    (component as any).rcAuditContext='SERVER-CONTEXT';
    (component as any).prefillForm({rc:110802});component.productionForm.get('rc')!.setValue(246777);
    (component as any).prepareSingleConfirm();expect(component.pendingRequest!.rc_audit_context).toBe('SERVER-CONTEXT');
    expect(component.confirmJsonString).not.toContain('SERVER-CONTEXT');
    component.foundProductions=[{rc:110802,licence_plate:'A'},{rc:246777,licence_plate:'B'}] as any;
    component.selectedIds=new Set([1]);(component as any).prepareFleetConfirm();
    expect(component.pendingRequest!.rc_audit_context).toBe('SERVER-CONTEXT');expect(component.pendingRequest!.productions[0].licence_plate).toBe('B');
    (component as any).resetPoliceState();(component as any).prepareSingleConfirm();expect(component.pendingRequest!.rc_audit_context).toBeUndefined();
  });
  it('conserve les quatre interrupteurs au pre remplissage et a la soumission meme desactives', () => {
    const flags = { civil_liability: true, vehicle_dual_control: false, vehicle_is_utility: true, vehicle_engine_type: false };
    (component as any).prefillForm({ ...flags, rc: 1000 });
    for (const [key, value] of Object.entries(flags)) {
      expect(component.productionForm.get(key)!.value).toBe(value);
    }
    component.productionForm.disable();
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(flags));
  });

  it('conserve les valeurs propres a chaque vehicule pour les quatre interrupteurs et la remorque', () => {
    const a = { civil_liability: true, vehicle_dual_control: false, vehicle_is_utility: true, vehicle_engine_type: false, vehicle_has_trailer: true, trailer_licence_plate: 'EX123RQ' };
    const b = { civil_liability: false, vehicle_dual_control: true, vehicle_is_utility: false, vehicle_engine_type: true, vehicle_has_trailer: false };
    component.foundProductions = [{ ...a, rc: 1000 }, { ...b, rc: 1000 }] as any;
    component.selectedIds = new Set([0, 1]);
    (component as any).prepareFleetConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(a));
    expect(component.pendingRequest!.productions[1]).toEqual(jasmine.objectContaining(b));
  });


  it('exige la cylindrée pour 05 et conserve la correction dans la requête', () => {
    (component as any).prefillForm({ vehicle_category: '05', vehicle_displacement: 0, rc: 1000 });
    const control = component.productionForm.get('vehicle_displacement')!;
    expect(control.invalid).toBeTrue();
    control.setValue(null);
    expect(control.invalid).toBeTrue();
    control.setValue(-1);
    expect(control.invalid).toBeTrue();
    control.setValue(100);
    expect(control.valid).toBeTrue();
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0].vehicle_displacement).toBe(100);
    component.productionForm.patchValue({ vehicle_category: '01', vehicle_displacement: 0 });
    expect(control.valid).toBeTrue();
  });

  it('ouvre le véhicule sélectionné sans cylindrée et bloque la confirmation flotte', () => {
    component.viewMode = 'fleet';
    component.foundProductions = [{ vehicle_category: '05', vehicle_displacement: 0 }] as any;
    component.selectedIds = new Set([0]);
    const prepare = spyOn<any>(component, 'prepareFleetConfirm');
    component.onSubmit();
    expect(prepare).not.toHaveBeenCalled();
    expect(component.expandedIndex).toBe(0);
    component.foundProductions[0].vehicle_displacement = 100;
    component.onSubmit();
    expect(prepare).toHaveBeenCalled();
  });

  it('conserve les huit valeurs après préremplissage et soumission individuelle, même désactivées', () => {
    (component as any).prefillForm({ ...finance, police_number: '1000-123-1', rc: 1000 });
    component.productionForm.disable();
    (component as any).prepareSingleConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(finance));
  });

  it('conserve les valeurs propres à chaque véhicule de la flotte', () => {
    component.foundProductions = [
      { ...finance, licence_plate: 'A', rc: 1000 },
      { ...finance, licence_plate: 'B', rc: 1000, carte_rose: 900, code_exoneration: '002' },
    ] as any;
    component.selectedIds = new Set([0, 1]);
    (component as any).prepareFleetConfirm();
    expect(component.pendingRequest!.productions[0]).toEqual(jasmine.objectContaining(finance));
    expect(component.pendingRequest!.productions[1].carte_rose).toBe(900);
    expect(component.pendingRequest!.productions[1].code_exoneration).toBe('002');
  });

  it('efface les anciennes valeurs lors du changement de police sans inventer de montants', () => {
    (component as any).prefillForm({ ...finance, rc: 1000 });
    (component as any).prefillForm({ rc: 1000 });
    (component as any).prepareSingleConfirm();
    const sent = component.pendingRequest!.productions[0];
    expect(sent.carte_rose).toBeNull();
    expect(sent.code_exoneration).toBeNull();
    expect(sent.vignette).toBeNull();
  });
});
