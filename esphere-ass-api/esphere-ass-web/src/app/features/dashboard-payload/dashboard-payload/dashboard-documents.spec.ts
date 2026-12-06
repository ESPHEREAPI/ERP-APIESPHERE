import { of } from 'rxjs';
import { DashboardPayloadComponent } from './dashboard-payload.component';

describe('Documents du tableau de bord', () => {
  let component: DashboardPayloadComponent;
  let service: any;
  let production: any;
  beforeEach(() => {
    production={reference:'PROD',certificates:[{reference:'P',download_link:'parent',police_number:'POL',
      child_certificate:{reference:'R',download_link:'child',state:{name:'active',label:'Valide'}}}]};
    service={getAllProductions:()=>of([{data:production}]),downloadProductionAsPdf:jasmine.createSpy().and.resolveTo()};
    const stocks={getStocksParBureau:()=>of({data:[
      {certTypeCode:'carte-rose',quantiteDisponible:2},
      {certTypeCode:'carte-rose',quantiteDisponible:3},
      {certTypeCode:'cima',quantiteDisponible:7}
    ]})};
    component=new DashboardPayloadComponent({} as any,service,stocks as any);
  });
  afterEach(()=>document.body.classList.remove('modal-open'));
  it('compte les deux documents sans confondre le stock',()=>{
    component.loadDashboardData();
    expect(component.stats.totalCertificates).toBe(2);
    expect(component.stats.cimaIssued).toBe(1);
    expect(component.stats.roseIssued).toBe(1);
    expect(component.stats.stockRemaining).toBe(0);
  });
  it('affiche et télécharge seulement le groupe rose choisi',async()=>{
    component.openDetail(production);
    component.selectDetailKind('rose');
    expect(component.detailCertificates[0].reference).toBe('R');
    expect(component.detailCertificates[0].police_number).toBe('POL');
    await component.downloadProductionById(production);
    expect(service.downloadProductionAsPdf).toHaveBeenCalledOnceWith([{download_link:'child',reference:'R'}],'rose-PROD');
  });
  it('transmet la référence choisie à l’aperçu commun',()=>{
    component.openPreview(production,'R');
    expect(component.previewReference).toBe('R');
    expect(component.previewProduction?.data).toBe(production);
  });
  it('utilise le stock CIMA partage sans additionner les cartes roses',()=>{
    component.session={agencyCode:'OFFICE'} as any;
    component.loadStockData();
    expect(component.stats.carteRoseCerts).toBe(7);
    expect(component.stats.stockRemaining).toBe(7);
    expect(component.stats.cimaCerts).toBe(7);
  });
});
