import {fakeAsync,tick} from '@angular/core/testing';
import {FormBuilder} from '@angular/forms';
import {of,Subject,throwError} from 'rxjs';
import {CertificateFormComponent} from './certificate-form.component';

describe('Stock control when a policy is loaded',()=>{
  let component:CertificateFormComponent;let certificates:any;let stocks:any;let payload:any;
  const control=(remaining=84)=>({officeCode:'BD1043',officeName:'Bonaberi',verified:true,remaining,delivered:100,used:100-remaining,threshold:50,critical:10,status:'NORMAL',reasonKey:null});
  const vehicle=(i:number)=>({police_number:'1043-1000000001',licence_plate:'PLATE-'+i,rc:i<3?0:i,vehicle_has_trailer:false,
    customer_type:'TSPM',customer_name:'CUSTOMER',vehicle_brand:'BRAND',vehicle_model:'MODEL',vehicle_category:'01',circulation_zone:'A',
    starts_at:'2026-12-03',ends_at:'2027-12-02'});
  beforeEach(()=>{
    payload={productions:Array.from({length:90},(_,i)=>vehicle(i))};
    certificates={checkPolice:jasmine.createSpy().and.callFake(()=>of(payload)),getFleetByPolice:jasmine.createSpy().and.returnValue(of([])),
      prepareCertificateRequest:jasmine.createSpy().and.callFake((request:any)=>of(request)),createCertificate:jasmine.createSpy()};
    stocks={checkCurrentOffice:jasmine.createSpy().and.returnValue(of({data:control()})),refreshCurrentOffice:jasmine.createSpy().and.returnValue(of({data:control()}))};
    component=new CertificateFormComponent(new FormBuilder(),certificates,{currentUserValue:{agencyCode:'BD1043',userapiasac:'ASAC-USER',canEdit:true,companyName:'117'}} as any,
      {instant:(key:string)=>key} as any,stocks);component.ngOnInit();
  });
  afterEach(()=>component.ngOnDestroy());
  function load(value='1043-1000000001') {component.onPoliceNumberInput({target:{value}} as any);tick(900);}
  it('checks immediately after lookup and proposes refresh before excluding any row',fakeAsync(()=>{
    load();expect(stocks.checkCurrentOffice).toHaveBeenCalledOnceWith('ASAC-USER');
    expect(component.stockRequestedUnits).toBe(90);expect(component.stockControl?.remaining).toBe(84);
    expect(component.selectedCount).toBe(90);expect(component.stockExcludedIds.size).toBe(0);expect(component.stockBlocksSubmission).toBeTrue();
    expect(component.showPolicyStockDialog).toBeTrue();component.closePolicyStockDialog();
    expect(component.showPolicyStockDialog).toBeFalse();expect(component.stockBlocksSubmission).toBeTrue();
    component.onSubmit();expect(component.pendingRequest).toBeNull();expect(certificates.createCertificate).not.toHaveBeenCalled();
  }));
  it('excludes zero and lowest positive RCs after refresh and submits only the retained selection',fakeAsync(()=>{
    load();component.checkLoadedStock(true);
    expect(stocks.refreshCurrentOffice).toHaveBeenCalledOnceWith('ASAC-USER');expect([...component.stockExcludedIds]).toEqual([0,1,2,3,4,5]);
    expect(component.selectedCount).toBe(84);expect(component.stockBlocksSubmission).toBeFalse();
    component.toggleSelection(0);expect(component.isSelected(0)).toBeFalse();
    component.toggleAll({target:{checked:true}} as any);expect(component.selectedCount).toBe(84);
    component.onSubmit();expect(component.pendingRequest!.productions.length).toBe(84);
    expect(component.pendingRequest!.productions.every(row=>row.rc>=6)).toBeTrue();expect(component.foundProductions.length).toBe(90);
    expect(certificates.createCertificate).not.toHaveBeenCalled();
  }));
  it('does not exclude rows if refreshed stock covers the request',fakeAsync(()=>{
    load();stocks.refreshCurrentOffice.and.returnValue(of({data:control(90)}));component.checkLoadedStock(true);
    expect(component.selectedCount).toBe(90);expect(component.stockExcludedIds.size).toBe(0);expect(component.stockBlocksSubmission).toBeFalse();
    expect(component.showPolicyStockDialog).toBeTrue();
  }));
  it('does not charge stock again for certificates already issued',fakeAsync(()=>{
    certificates.getFleetByPolice.and.returnValue(of([{licencePlate:'PLATE-0'}]));load();
    expect(component.stockRequestedUnits).toBe(89);component.checkLoadedStock(true);
    expect(component.stockExcludedIds.size).toBe(5);expect(component.stockSelectedUnits).toBe(84);expect(component.isSelected(0)).toBeFalse();
  }));
  it('never excludes from an unknown stock and blocks submission when checking fails',fakeAsync(()=>{
    load();stocks.refreshCurrentOffice.and.returnValue(throwError(()=>({status:503})));component.checkLoadedStock(true);
    expect(component.stockExcludedIds.size).toBe(0);expect(component.selectedCount).toBe(90);expect(component.stockBlocksSubmission).toBeTrue();
    component.onSubmit();expect(component.pendingRequest).toBeNull();
  }));
  it('ignores a late stock response after loading another policy',fakeAsync(()=>{
    const old=new Subject<any>();stocks.checkCurrentOffice.and.returnValues(old,of({data:control(84)}));load();
    payload={productions:[vehicle(10),vehicle(11)]};load('1043-1000000002');
    old.next({data:control(0)});old.complete();expect(component.foundProductions.length).toBe(2);expect(component.stockControl?.remaining).toBe(84);
    expect(component.stockExcludedIds.size).toBe(0);
  }));
  it('clears the previous policy stock allocation when returning to manual entry',fakeAsync(()=>{
    load();component.checkLoadedStock(true);expect(component.stockExcludedIds.size).toBe(6);
    component.backToForm();expect(component.stockCheckActivated).toBeFalse();expect(component.stockExcludedIds.size).toBe(0);
    expect(component.selectedCount).toBe(0);expect(component.foundProductions.length).toBe(0);expect(component.viewMode).toBe('form');
    expect(component.pendingRequest).toBeNull();
  }));
  it('checks one vehicle with a trailer as two units and blocks it when one unit remains',fakeAsync(()=>{
    payload={productions:[{...vehicle(10),vehicle_has_trailer:true}]};
    stocks.checkCurrentOffice.and.returnValue(of({data:control(1)}));load();
    expect(component.stockRequestedUnits).toBe(2);expect(component.stockBlocksSubmission).toBeTrue();
    stocks.refreshCurrentOffice.and.returnValue(of({data:control(1)}));component.checkLoadedStock(true);
    expect(component.stockExcludedIds.has(0)).toBeTrue();expect(component.stockSelectedUnits).toBe(0);expect(component.stockBlocksSubmission).toBeTrue();
  }));
});
