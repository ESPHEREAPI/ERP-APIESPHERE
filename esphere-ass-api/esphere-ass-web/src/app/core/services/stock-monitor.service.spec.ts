import {fakeAsync,tick,discardPeriodicTasks} from '@angular/core/testing';
import {BehaviorSubject,Subject,of,throwError} from 'rxjs';
import {StockMonitorService,STOCK_REFRESH_TIMEOUT_MS} from './stock-monitor.service';

describe('Office stock monitoring',()=>{
  let sessions:BehaviorSubject<any>;let stock:any;let monitor:StockMonitorService;
  const state=(office='BD1043')=>({officeCode:office,officeName:'Bonaberi',verified:true,remaining:84,delivered:100,used:16,threshold:50,critical:10,status:'NORMAL',reasonKey:null});
  beforeEach(()=>{
    sessions=new BehaviorSubject<any>(null);
    stock={currentOffice$:new BehaviorSubject(null),refreshCurrentOffice:jasmine.createSpy().and.returnValue(of({data:state()})),
      checkCurrentOffice:jasmine.createSpy().and.returnValue(of({data:state()}))};
    monitor=new StockMonitorService({currentUser$:sessions} as any,stock);monitor.start();
  });
  it('checks and synchronizes the selected ASAC account at login, then checks periodically',fakeAsync(()=>{
    tick(1);expect(stock.refreshCurrentOffice).not.toHaveBeenCalled();
    sessions.next({profilType:'PAYLOAD',userapiasac:'ASAC-USER',agencyCode:'BD1043'});tick(0);
    expect(stock.refreshCurrentOffice).toHaveBeenCalledOnceWith('ASAC-USER');expect(monitor.state$.value?.remaining).toBe(84);
    tick(120000);expect(stock.checkCurrentOffice).toHaveBeenCalledOnceWith('ASAC-USER');
    sessions.next(null);tick(120000);expect(stock.checkCurrentOffice).toHaveBeenCalledTimes(1);expect(monitor.state$.value).toBeNull();discardPeriodicTasks();
  }));
  it('represents an API error as unverified and never as zero remaining',fakeAsync(()=>{
    stock.refreshCurrentOffice.and.returnValue(throwError(()=>({status:503})));
    sessions.next({profilType:'PAYLOAD',userapiasac:'ASAC-USER',agencyCode:'BD1043'});tick(0);
    expect(monitor.state$.value?.verified).toBeFalse();expect(monitor.state$.value?.remaining).toBeNull();expect(monitor.state$.value?.status).toBe('UNKNOWN');
    discardPeriodicTasks();
  }));
  it('ignores stale results when the connected office changes',fakeAsync(()=>{
    const first=new Subject<any>();stock.refreshCurrentOffice.and.returnValues(first,of({data:state('BD1000')}));
    sessions.next({profilType:'PAYLOAD',userapiasac:'U1',agencyCode:'BD1043'});tick(0);
    sessions.next({profilType:'PAYLOAD',userapiasac:'U2',agencyCode:'BD1000'});tick(0);first.next({data:state('BD1043')});
    expect(monitor.state$.value?.officeCode).toBe('BD1000');discardPeriodicTasks();
  }));
  it('confirms a manual refresh even when the exhausted quantity does not change',fakeAsync(()=>{
    const empty={...state(),remaining:0,used:100,status:'RUPTURE'};
    stock.refreshCurrentOffice.and.returnValue(of({data:empty}));
    sessions.next({profilType:'PAYLOAD',userapiasac:'ASAC-USER',agencyCode:'BD1043'});tick(0);
    const first=monitor.feedback$.value;tick(1000);monitor.refresh();
    expect(stock.refreshCurrentOffice).toHaveBeenCalledTimes(2);
    expect(monitor.feedback$.value?.messageKey).toBe('STOCK_CHECK.UPDATED_EMPTY');
    expect(monitor.feedback$.value?.checkedAt).toBeGreaterThan(first!.checkedAt);
    expect(monitor.busy$.value).toBeFalse();discardPeriodicTasks();
  }));
  it('stops an unresponsive refresh, reports the timeout and prevents duplicate clicks while waiting',fakeAsync(()=>{
    sessions.next({profilType:'PAYLOAD',userapiasac:'ASAC-USER',agencyCode:'BD1043'});tick(0);
    stock.refreshCurrentOffice.and.returnValue(new Subject<any>());
    monitor.refresh();monitor.refresh();expect(stock.refreshCurrentOffice).toHaveBeenCalledTimes(2);
    expect(monitor.busy$.value).toBeTrue();expect(monitor.feedback$.value).toBeNull();
    tick(STOCK_REFRESH_TIMEOUT_MS);
    expect(monitor.busy$.value).toBeFalse();expect(monitor.state$.value?.reasonKey).toBe('STOCK_CHECK.TIMEOUT');
    expect(monitor.feedback$.value?.success).toBeFalse();expect(stock.currentOffice$.value.verified).toBeFalse();
    discardPeriodicTasks();
  }));
  it('does not start stock requests for the ESPHERE portal',fakeAsync(()=>{
    sessions.next({profilType:'ESPHERE',userapiasac:'USER',agencyCode:'BD1043'});tick(0);
    expect(stock.refreshCurrentOffice).not.toHaveBeenCalled();discardPeriodicTasks();
  }));
});
