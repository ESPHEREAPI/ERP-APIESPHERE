import { TestBed, ComponentFixture } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { of, Subject, throwError } from 'rxjs';
import { RcAuditReportComponent } from './rc-audit-report.component';
import { RcAuditService, RcAuditEntry, RcAuditReport } from './rc-audit.service';
import { SidebarComponent } from '../../../shared/sidebar/sidebar.component';

const accepted:RcAuditEntry={id:'one',context:'context',sourceKey:'source',actor:'producer-login',producer:'ASAC-USER',loadedBy:'loader',office:'BD1043',officeName:'Bonaberi',policy:'1009-1030000049',plate:'LT-TEST',chassis:'CHASSIS',starts:'2026-12-26',ends:'2027-12-25',initialRc:110802,submittedRc:246777,outcome:'ACCEPTED',attemptedAt:'2026-12-02T14:00:00Z',acceptedAt:'2026-12-02T14:01:00Z',production:'PROD-ONE',certificates:'ATD-ONE',response:'OK'};
const rejected:RcAuditEntry={...accepted,id:'rejected',submittedRc:110802,outcome:'REJECTED',production:null,certificates:null,response:'RC 110802, plancher 246777, tarif annuel 290326'};
const report:RcAuditReport={entries:[rejected,accepted],totalDue:135975,reductions:0,acceptedCount:1,generatedAt:'2026-12-02T14:01:00Z',generatedBy:'admin-login'};
describe('RC audit administrator statement',()=>{
  let fixture:ComponentFixture<RcAuditReportComponent>;let component:RcAuditReportComponent;let service:any;
  beforeEach(async()=>{
    service={offices:jasmine.createSpy().and.returnValue(of([{id:'BD1043',name:'Bureau Bonaberi'},{id:'BD1000',name:'Bureau siège'}])),producers:jasmine.createSpy().and.returnValue(of([{id:'ASAC-USER',name:'Nom complet du producteur'}])),report:jasmine.createSpy().and.returnValue(of(report)),history:jasmine.createSpy().and.returnValue(of([rejected,accepted]))};
    await TestBed.configureTestingModule({imports:[RcAuditReportComponent],providers:[provideTranslateService(),{provide:RcAuditService,useValue:service}]}).compileComponents();
    fixture=TestBed.createComponent(RcAuditReportComponent);component=fixture.componentInstance;fixture.detectChanges();
  });
  afterEach(()=>fixture.destroy());
  it('counts only confirmed RC differences and renders the actual certificate reference',()=>{
    expect(component.accepted.length).toBe(1);expect(component.groups[0].due).toBe(135975);
    expect(component.attempts.length).toBe(1);expect(fixture.nativeElement.textContent).toContain('ATD-ONE');
    expect(fixture.nativeElement.textContent).toContain('admin-login');
  });
  it('keeps reductions, unknown original RC and unconfirmed attempts out of amounts due',()=>{
    component.report={...report,entries:[accepted,{...accepted,id:'lower',initialRc:300000,submittedRc:250000},
      {...accepted,id:'unknown',initialRc:null},{...accepted,id:'pending',outcome:'PENDING'}]};
    expect(component.groups[0].due).toBe(135975);expect(component.unknownBaselineCount).toBe(1);expect(component.pendingCount).toBe(1);
  });
  it('loads the full source history including ASAC messages without interpreting them as HTML',()=>{
    service.history.and.returnValue(of([{...rejected,response:'<img src=x onerror=alert(1)> plancher 246777'},accepted]));
    component.showHistory(accepted);fixture.detectChanges();
    expect(service.history).toHaveBeenCalledWith('context','source');
    expect(fixture.nativeElement.querySelector('.rc-history pre').textContent).toContain('plancher 246777');
    expect(fixture.nativeElement.querySelector('.rc-history img')).toBeNull();
  });
  it('ignores stale history responses after selecting a different vehicle',()=>{
    const first=new Subject<RcAuditEntry[]>();const second=new Subject<RcAuditEntry[]>();service.history.and.returnValues(first,second);
    component.showHistory(accepted);component.showHistory({...accepted,id:'next',sourceKey:'next'});
    second.next([{...accepted,id:'next'}]);first.next([rejected]);
    expect(component.history[0].id).toBe('next');expect(component.selected!.sourceKey).toBe('next');
  });
  it('clears a previous statement on failure and prevents printing stale financial results',()=>{
    const print=spyOn(window,'print');service.report.and.returnValue(throwError(()=>({status:403})));
    component.load();component.print();expect(component.report).toBeNull();expect(component.error).toBe('RC_AUDIT.LOAD_ERROR');expect(print).not.toHaveBeenCalled();
  });
  it('prints the loaded statement with its captured filters',()=>{
    const print=spyOn(window,'print');component.office='BD1000';component.print();
    expect(print).toHaveBeenCalledTimes(1);expect(component.printedFilters.office).toBe('');
  });
  it('hides the menu from every non administrator, including unenriched sessions',()=>{
    const canSee=(profile:any)=>SidebarComponent.prototype.canSeeMenu.call({userSession:profile?{profilAgent:profile}:null} as any,'rc-audit');
    expect(canSee('ADMINISTRATEUR')).toBeTrue();
    for(const profile of ['PRODUCTEUR','SUPER_PRODUCTEUR','CHEF_BUREAU_DIRECT_SIEGE',null])expect(canSee(profile)).toBeFalse();
  });
  it('loads the office directory and keeps producer selection disabled until an office is selected',()=>{
    expect(service.offices).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.querySelector('#rc-producer').disabled).toBeTrue();
    expect(fixture.nativeElement.querySelector('#rc-office').textContent).toContain('Bureau Bonaberi');
    component.office='BD1043';component.onOfficeChange();fixture.detectChanges();
    expect(service.producers).toHaveBeenCalledWith('BD1043');
    expect(fixture.nativeElement.querySelector('#rc-producer').textContent).toContain('Nom complet du producteur');
  });
  it('clears the former producer and ignores results for a previously selected office',()=>{
    const old=new Subject<any[]>();const current=new Subject<any[]>();service.producers.and.returnValues(old,current);
    component.office='BD1043';component.onOfficeChange();component.producer='OLD';
    component.office='BD1000';component.onOfficeChange();expect(component.producer).toBe('');
    current.next([{id:'NEW',name:'Current producer'}]);old.next([{id:'OLD',name:'Former producer'}]);
    expect(component.producers.map(p=>p.id)).toEqual(['NEW']);
    component.office='';component.onOfficeChange();expect(component.producers).toEqual([]);
  });
  it('captures full names for printing without changing the ASAC filter identifiers',()=>{
    component.office='BD1043';component.onOfficeChange();component.producer='ASAC-USER';component.load();
    expect(component.printedFilters.officeName).toBe('Bureau Bonaberi');expect(component.printedFilters.producerName).toBe('Nom complet du producteur');
    expect(service.report).toHaveBeenCalledWith(component.from,component.to,'BD1043','ASAC-USER');
    component.report={...report,producerNames:{'ASAC-USER':'Nom complet dans le rapport'}};fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Nom complet dans le rapport');
  });
  it('shows lookup failures and allows retrying without reusing another office producer',()=>{
    service.producers.and.returnValue(throwError(()=>({status:500})));
    component.office='BD1043';component.producer='OLD';component.onOfficeChange();fixture.detectChanges();
    expect(component.producer).toBe('');expect(component.producerError).toBe('RC_AUDIT.DIRECTORY_ERROR');
    expect(fixture.nativeElement.querySelector('#rc-producer').disabled).toBeTrue();
    service.producers.and.returnValue(of([{id:'RETRY',name:'Producer retry'}]));component.onOfficeChange();
    expect(component.producerError).toBe('');expect(component.producers[0].id).toBe('RETRY');
  });
});
