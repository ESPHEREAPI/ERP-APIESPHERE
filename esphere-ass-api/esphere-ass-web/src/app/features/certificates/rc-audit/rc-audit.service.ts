import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { AuthService } from '../../../core/auth/auth.service';
import { environment } from '../../../../environments/environment';
export interface RcAuditOption { id:string; name:string; }
export interface RcAuditEntry {
  id:string; context:string; sourceKey:string; actor:string; producer:string; loadedBy:string;
  office:string; officeName:string; policy:string; plate:string; chassis:string; starts:string; ends:string;
  acceptedAt?:string|null; initialRc:number|null; submittedRc:number|null; outcome:string; attemptedAt:string;
  production:string|null; certificates:string|null; response:string|null;
}
export interface RcAuditReport {
  entries:RcAuditEntry[]; totalDue:number; reductions:number; acceptedCount:number; generatedAt:string; generatedBy:string; producerNames?:Record<string,string>;
}
@Injectable({providedIn:'root'})
export class RcAuditService {
  private readonly url=`${environment.apiUrl}/gateway-proxy/api/esphere-ass-microservice-admin/certificates/rc-audit`;
  constructor(private http:HttpClient,private auth:AuthService) {}
  private params() { return new HttpParams().set('username',this.auth.currentUserValue?.userapiasac || ''); }
  report(from:string,to:string,office:string,producer:string) {
    return this.http.get<RcAuditReport>(this.url,{params:this.params().set('from',from).set('to',to).set('office',office.trim()).set('producer',producer.trim())});
  }
  offices() { return this.http.get<RcAuditOption[]>(`${this.url}/offices`,{params:this.params()}); }
  producers(office:string) { return this.http.get<RcAuditOption[]>(`${this.url}/producers`,{params:this.params().set('office',office)}); }
  history(context:string,sourceKey:string) {
    return this.http.get<RcAuditEntry[]>(`${this.url}/history`,{params:this.params().set('context',context).set('sourceKey',sourceKey)});
  }
}
