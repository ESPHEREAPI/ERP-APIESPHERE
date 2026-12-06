import { Injectable } from '@angular/core';
import { BehaviorSubject, EMPTY, Subject, merge, of, timer, TimeoutError } from 'rxjs';
import { catchError, distinctUntilChanged, finalize, map, switchMap, tap, timeout } from 'rxjs/operators';
import { AuthService } from '../auth/auth.service';
import { StockService, OfficeStockControl } from './stock.service';

export const STOCK_REFRESH_TIMEOUT_MS=45000;
export interface StockRefreshFeedback { success:boolean; messageKey:string; checkedAt:number; remaining:number|null; }

@Injectable({providedIn:'root'})
export class StockMonitorService {
  readonly state$=new BehaviorSubject<OfficeStockControl|null>(null);
  readonly busy$=new BehaviorSubject(false);
  readonly feedback$=new BehaviorSubject<StockRefreshFeedback|null>(null);
  readonly openNotice$=new Subject<void>();
  showNotice():void {this.openNotice$.next();}
  private refresh$=new Subject<boolean>();
  private started=false;
  constructor(private auth:AuthService,private stock:StockService) {}
  start(): void {
    if(this.started) return; this.started=true;
    this.auth.currentUser$.pipe(
      distinctUntilChanged((a,b)=>a?.userapiasac===b?.userapiasac && a?.agencyCode===b?.agencyCode && a?.profilType===b?.profilType),
      switchMap(session=>{
        this.state$.next(null);
        this.feedback$.next(null);
        this.stock.currentOffice$.next(null);
        if(session?.profilType!=='PAYLOAD' || !session.userapiasac || !session.agencyCode) return EMPTY;
        const username=session.userapiasac, officeCode=session.agencyCode;
        return merge(timer(0,120000).pipe(map(count=>count===0)),this.refresh$).pipe(switchMap(refresh=>{
          this.busy$.next(true);
          if(refresh) this.feedback$.next(null);
          return (refresh?this.stock.refreshCurrentOffice(username):this.stock.checkCurrentOffice(username)).pipe(
            timeout({first:STOCK_REFRESH_TIMEOUT_MS}),
            map(response=>response.data),
            catchError(error=>of({officeCode,officeName:officeCode,verified:false,remaining:null,delivered:null,used:null,
              threshold:50,critical:10,status:'UNKNOWN',reasonKey:error instanceof TimeoutError?'STOCK_CHECK.TIMEOUT':'STOCK_CHECK.UNAVAILABLE'} as OfficeStockControl)),
            tap(state=>{
              if(refresh) this.feedback$.next({success:state.verified,
                messageKey:!state.verified?'STOCK_CHECK.REFRESH_FAILED':state.remaining===0?'STOCK_CHECK.UPDATED_EMPTY':'STOCK_CHECK.UPDATED',
                checkedAt:Date.now(),remaining:state.remaining});
            }),
            finalize(()=>this.busy$.next(false)));
        }));
      })
    ).subscribe(state=>{this.state$.next(state);this.stock.currentOffice$.next(state);});
  }
  refresh(): void {if(!this.busy$.value) this.refresh$.next(true);}
}
