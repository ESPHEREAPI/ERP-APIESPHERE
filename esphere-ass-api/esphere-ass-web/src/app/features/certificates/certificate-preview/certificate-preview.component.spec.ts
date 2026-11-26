import { SimpleChange } from '@angular/core';
import { CertificatePreviewComponent } from './certificate-preview.component';

describe('Aperçu des flottes par groupe', () => {
  let component: CertificatePreviewComponent;
  let service: any;
  beforeEach(() => {
    service = { buildCertificatesPdf: jasmine.createSpy().and.resolveTo(new Blob(['pdf'])), triggerDownload: jasmine.createSpy() };
    component = new CertificatePreviewComponent(service, {} as any);
    component.production = { data: { reference: 'FLEET', certificates: Array.from({length:500}, (_, i) => ({
      reference:'P'+i, download_link:'parent'+i, police_number:'POLICE',
      child_certificate:{reference:'R'+i,download_link:'rose'+i,state:{label:'Valide'}}
    })) } } as any;
    component.visible = true;
    component.ngOnChanges({visible:new SimpleChange(false,true,false)});
  });
  afterEach(() => component.ngOnDestroy());
  it('affiche 500 CIMA puis 500 Cartes Roses sans les mélanger', () => {
    expect(component.certs.length).toBe(500);
    expect(component.certs[0].reference).toBe('P0');
    component.selectKind('rose');
    expect(component.certs.length).toBe(500);
    expect(component.certs[499].reference).toBe('R499');
    expect(component.certs[0].police_number).toBe('POLICE');
  });
  it('exporte tout le groupe rose dans l’ordre', async () => {
    component.selectKind('rose');
    await component.downloadAllPdf();
    const certs=service.buildCertificatesPdf.calls.mostRecent().args[0];
    expect(certs.length).toBe(500);
    expect(certs.every((c:any)=>c.reference.startsWith('R'))).toBeTrue();
    expect(service.triggerDownload.calls.mostRecent().args[1]).toBe('rose-FLEET.pdf');
  });
  it('ouvre directement le bon onglet depuis une Carte Rose', () => {
    component.initialReference='R42';
    component.ngOnChanges({initialReference:new SimpleChange(null,'R42',false)});
    expect(component.documentKind).toBe('rose');
    expect(component.activeCert?.reference).toBe('R42');
  });
  it('ne crée pas de Carte Rose pour un certificat sans enfant', () => {
    component.production!.data.certificates[0].child_certificate=null;
    component.ngOnChanges({production:new SimpleChange(null,component.production,false)});
    expect(component.parentCertificates.length).toBe(500);
    expect(component.roseCertificates.length).toBe(499);
  });
  it('affiche une erreur de téléchargement individuel dans la fenêtre', async () => {
    service.downloadSingleCertAsPdf = jasmine.createSpy().and.rejectWith(new Error('Document indisponible : P0'));
    await component.downloadPdf(component.certs[0]);
    expect(component.batchError).toBe('Document indisponible : P0');
    expect(component.downloadingRef).toBeNull();
  });
});
