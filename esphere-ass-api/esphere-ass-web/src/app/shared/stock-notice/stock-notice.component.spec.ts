import {TestBed,ComponentFixture} from '@angular/core/testing';
import {provideTranslateService,TranslateService} from '@ngx-translate/core';
import {BehaviorSubject,Subject} from 'rxjs';
import {StockNoticeComponent} from './stock-notice.component';
import {StockMonitorService} from '../../core/services/stock-monitor.service';

describe('Stock notice',()=>{
  let fixture:ComponentFixture<StockNoticeComponent>;let monitor:any;
  beforeEach(async()=>{
    monitor={feedback$:new BehaviorSubject<any>(null),openNotice$:new Subject<void>(),state$:new BehaviorSubject<any>(null),busy$:new BehaviorSubject(false),start:jasmine.createSpy(),refresh:jasmine.createSpy()};
    await TestBed.configureTestingModule({imports:[StockNoticeComponent],providers:[provideTranslateService(),{provide:StockMonitorService,useValue:monitor}]}).compileComponents();
    fixture=TestBed.createComponent(StockNoticeComponent);fixture.detectChanges();
  });
  afterEach(()=>fixture.destroy());
  const snapshot=(status='ALERTE')=>({officeCode:'BD1043',officeName:'Bonaberi',verified:true,remaining:50,threshold:50,critical:10,status});
  it('shows the office, remaining quantity, threshold and refresh action',()=>{
    monitor.state$.next(snapshot());fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="dialog"]')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('BD1043');expect(fixture.nativeElement.textContent).toContain('50');
    fixture.nativeElement.querySelector('button.btn-primary').click();expect(monitor.refresh).toHaveBeenCalledTimes(1);
  });
  it('does not repeatedly reopen an acknowledged warning at every poll',()=>{
    monitor.state$.next(snapshot());fixture.componentInstance.visible=false;monitor.state$.next({...snapshot(),remaining:49});
    expect(fixture.componentInstance.visible).toBeFalse();monitor.state$.next({...snapshot('RUPTURE'),remaining:0});
    expect(fixture.componentInstance.visible).toBeTrue();
  });
  it('shows a translated dated result when refresh confirms the same exhausted stock',()=>{
    const translate=TestBed.inject(TranslateService);
    translate.setTranslation('fr',{STOCK_CHECK:{UPDATED_EMPTY:'Actualisation terminée : stock toujours épuisé'}});
    translate.setTranslation('en',{STOCK_CHECK:{UPDATED_EMPTY:'Update completed: stock still exhausted'}});
    monitor.state$.next({...snapshot('RUPTURE'),remaining:0});
    monitor.feedback$.next({success:true,messageKey:'STOCK_CHECK.UPDATED_EMPTY',checkedAt:new Date(2026,11,2,10,15,0).getTime(),remaining:0});
    translate.use('fr').subscribe();fixture.detectChanges();
    const result=()=>fixture.nativeElement.querySelector('[data-testid="stock-refresh-result"]').textContent;
    expect(result()).toContain('Actualisation terminée');expect(result()).toContain('02/12/2026');
    translate.use('en').subscribe();fixture.detectChanges();expect(result()).toContain('Update completed');
  });
  it('keeps an open dialog visible so a successful replenishment can be acknowledged',()=>{
    monitor.state$.next(snapshot());monitor.feedback$.next({success:true,messageKey:'STOCK_CHECK.UPDATED',checkedAt:Date.now(),remaining:84});
    monitor.state$.next({...snapshot('NORMAL'),remaining:84});fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-testid="stock-refresh-result"]')).not.toBeNull();
  });
  it('translates the notice in the selected language and does not announce zero on failure',()=>{
    const translate=TestBed.inject(TranslateService);
    translate.setTranslation('fr',{STOCK_CHECK:{UNKNOWN:'Stock non vérifié'}});
    translate.setTranslation('en',{STOCK_CHECK:{UNKNOWN:'Stock not verified'}});
    monitor.state$.next({...snapshot('UNKNOWN'),verified:false,remaining:null});
    translate.use('fr').subscribe();fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('Stock non vérifié');
    translate.use('en').subscribe();fixture.detectChanges();expect(fixture.nativeElement.textContent).toContain('Stock not verified');
    expect(fixture.nativeElement.querySelector('.stock-notice-count')).toBeNull();
  });
});
