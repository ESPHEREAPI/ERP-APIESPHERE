import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { SuspensionComponent } from './suspension.component';
import { CertificateService } from '../../../core/services/certificate.service';

describe('Suspension eligibility', () => {
  let fixture: ComponentFixture<SuspensionComponent>;
  let component: SuspensionComponent;
  let service: any;
  beforeEach(async () => {
    service={getMotifs:jasmine.createSpy().and.returnValue(of([])),
      getHistoriqueByOfficeAndType:jasmine.createSpy().and.returnValue(of([])),
      suspendCertificate:jasmine.createSpy().and.returnValue(of({}))};
    await TestBed.configureTestingModule({imports:[SuspensionComponent],
      providers:[provideTranslateService(),{provide:CertificateService,useValue:service}]}).compileComponents();
    fixture=TestBed.createComponent(SuspensionComponent); component=fixture.componentInstance; fixture.detectChanges();
    component.searchValue='ATD-TEST'; component.resolvedReference='ATD-TEST'; component.motifCode='SUS004';
  });
  afterEach(() => fixture.destroy());
  it('prevents another suspension and translates the warning for a suspended certificate', () => {
    for (const state of ['suspended','Suspendu']) {
      component.previewCert={reference:'ATD-TEST',stateName:state} as any;
      component.isConfirming=true; component.confirm();
      expect(component.canSubmit).toBeFalse(); expect(component.stateWarning).toBe('SUSPENSION.ALREADY_SUSPENDED');
    }
    const translate=TestBed.inject(TranslateService);
    translate.setTranslation('fr',{SUSPENSION:{ALREADY_SUSPENDED:'Attestation déjà suspendue'}});
    translate.use('fr').subscribe(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Attestation déjà suspendue');
    expect(fixture.nativeElement.querySelector('button.btn-warning').disabled).toBeTrue();
    expect(service.suspendCertificate).not.toHaveBeenCalled();
  });
  it('requires a resolved eligible certificate and confirmation before submitting', () => {
    expect(component.canSubmit).toBeFalse();
    component.previewCert={reference:'ATD-TEST',stateName:'active'} as any;
    component.confirm(); expect(service.suspendCertificate).not.toHaveBeenCalled();
    component.openConfirm(); component.confirm();
    expect(service.suspendCertificate).toHaveBeenCalledOnceWith('ATD-TEST','SUS004');
  });
  it('blocks cancelled, terminated and replaced certificates', () => {
    for (const state of ['cancelled','terminated','replaced']) {
      component.previewCert={reference:'ATD-TEST',stateName:state} as any;
      expect(component.canSubmit).toBeFalse(); expect(component.stateWarning).toBe('SUSPENSION.STATE_BLOCKED');
    }
  });
});
