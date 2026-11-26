import { of } from 'rxjs';
import { ConsultationComponent } from '../components/consultation/consultation.component';
import { OrdonnanceComponent } from '../components/ordonnance/ordonnance.component';
import { ExamenComponent } from '../components/examen/examen.component';

describe('Prestation filters', () => {
 for (const role of ['PRESTATAIRE', 'SERVICE_SANTE', 'SUP_ADMIN']) {
  for (const kind of ['consultation', 'ordonnance', 'examen']) {
   it(kind + ' preserves scope for ' + role, () => {
    const auth: any={getStoredUser:()=>({profilCode:role,prestataireId:'A'})};
    const api:any={getConsultationsPaginees:jasmine.createSpy().and.returnValue(of({content:[],totalElements:0,totalPages:0,currentPage:0})),
      getPrestationsPaginees:jasmine.createSpy().and.returnValue(of({content:[],totalElements:0,totalPages:0,currentPage:0}))};
    const c:any=kind==='consultation' ? new ConsultationComponent(api,auth,{getBoolean:()=>of(false)} as any)
      : kind==='ordonnance' ? new OrdonnanceComponent(api,{} as any,auth) : new ExamenComponent(api,{} as any,auth);
    c.ngOnInit();
    c.filtrePrestataire='B'; c.chargerPage(0);
    const spy=kind==='consultation'?api.getConsultationsPaginees:api.getPrestationsPaginees;
    expect(spy.calls.mostRecent().args[2].prestataireId).toBe(role==='PRESTATAIRE'?'A':'B');
    if(kind!=='consultation') {c.reinitialiserFiltres();expect(spy.calls.mostRecent().args[2].prestataireId).toBe(role==='PRESTATAIRE'?'A':undefined);}
    c.ngOnDestroy();
   });
  }
 }
});
