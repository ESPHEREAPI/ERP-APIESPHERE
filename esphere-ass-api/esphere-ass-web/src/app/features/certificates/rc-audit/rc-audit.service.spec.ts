import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AuthService } from '../../../core/auth/auth.service';
import { environment } from '../../../../environments/environment';
import { RcAuditService } from './rc-audit.service';
describe('RC audit API transport',()=>{
  let service:RcAuditService;let http:HttpTestingController;
  beforeEach(()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting(),{provide:AuthService,useValue:{currentUserValue:{userapiasac:'ADMIN-ID'}}}]});
    service=TestBed.inject(RcAuditService);http=TestBed.inject(HttpTestingController);
  });
  afterEach(()=>http.verify());
  it('uses the configured gateway, current ASAC account and explicit accounting filters',()=>{
    service.report('2026-12-01','2026-12-31',' BD1043 ',' PRODUCER ').subscribe();
    const req=http.expectOne(r=>r.url===`${environment.apiUrl}/gateway-proxy/api/esphere-ass-microservice-admin/certificates/rc-audit`);
    expect(req.request.params.get('username')).toBe('ADMIN-ID');expect(req.request.params.get('office')).toBe('BD1043');
    expect(req.request.params.get('producer')).toBe('PRODUCER');req.flush({entries:[],totalDue:0,reductions:0,acceptedCount:0,generatedAt:'',generatedBy:'admin'});
  });
  it('requests all attempts of the selected immutable source reference',()=>{
    service.history('context','key').subscribe();const req=http.expectOne(r=>r.url.endsWith('/rc-audit/history'));
    expect(req.request.params.get('context')).toBe('context');expect(req.request.params.get('sourceKey')).toBe('key');req.flush([]);
  });
  it('loads offices and only the selected office producers through the authenticated gateway',()=>{
    service.offices().subscribe();const offices=http.expectOne(r=>r.url.endsWith('/rc-audit/offices'));expect(offices.request.params.get('username')).toBe('ADMIN-ID');offices.flush([]);
    service.producers('BD1043').subscribe();const producers=http.expectOne(r=>r.url.endsWith('/rc-audit/producers'));
    expect(producers.request.params.get('office')).toBe('BD1043');expect(producers.request.params.get('username')).toBe('ADMIN-ID');producers.flush([]);
  });
});
