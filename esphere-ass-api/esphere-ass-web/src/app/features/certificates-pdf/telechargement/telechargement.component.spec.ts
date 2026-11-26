import { of, throwError } from 'rxjs';
import { PDFDocument } from 'pdf-lib';
import { CertificateService } from '../../../core/services/certificate.service';
import { TelechargementComponent } from './telechargement.component';

describe('Téléchargements CIMA et cartes roses', () => {
  let component: TelechargementComponent;
  let service: CertificateService;
  let original: any;
  let download: jasmine.Spy;

  beforeEach(async () => {
    service = new CertificateService({} as any, {} as any);
    const source = await PDFDocument.create();
    source.addPage([120, 80]);
    const rosePdf = new Blob([await source.save()], { type: 'application/pdf' });
    const png = Uint8Array.from(atob('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jp1kAAAAASUVORK5CYII='), c => c.charCodeAt(0));
    spyOn(service, 'downloadPdf').and.callFake(reference => of(reference === 'ROSE'
      ? rosePdf : new Blob([png], { type: 'image/png' })));
    download = spyOn(service, 'triggerDownload');
    original = [{ status: 200, data: { reference: 'PROD', certificates: [{
      reference: 'CIMA', download_link: 'parent', insured_name: 'Assuré', licence_plate: 'TEST',
      starts_at: '2026-10-20', ends_at: '2027-10-19',
      child_certificate: { reference: 'ROSE', download_link: 'child', state: { label: 'Valide' } }
    }] } }];
    spyOn(service, 'getAllProductions').and.returnValue(of(original));
    component = new TelechargementComponent(service, { instant: (key: string) => key } as any);
    spyOn(component, 'showToast');
    component.loadData();
  });

  it('liste et compte CIMA et rose sans modifier la réponse API', () => {
    expect(component.totalCertificates).toBe(2);
    expect(component.filteredProductions[0].data.certificates.map((c: any) => c.document_kind)).toEqual(['cima', 'rose']);
    const rose = component.filteredProductions[0].data.certificates[1];
    expect(rose.reference).toBe('ROSE');
    expect(rose.insured_name).toBe('Assuré');
    expect(rose.starts_at).toBe('2026-10-20');
    expect(original[0].data.certificates.length).toBe(1);
    expect(original[0].data.certificates[0].child_certificate.reference).toBe('ROSE');
  });

  it('convertit une image en un vrai PDF téléchargeable', async () => {
    await component.downloadFromApi(component.filteredProductions[0].data.certificates[0], 0, 0);
    const [blob, filename] = download.calls.mostRecent().args;
    expect(filename).toBe('CIMA.pdf');
    expect(blob.type).toBe('application/pdf');
    expect((await PDFDocument.load(await blob.arrayBuffer())).getPageCount()).toBe(1);
    expect(component.downloadingCount).toBe(0);
  });

  it('télécharge la carte rose avec sa propre référence', async () => {
    await component.downloadFromApi(component.filteredProductions[0].data.certificates[1], 0, 1);
    expect(service.downloadPdf).toHaveBeenCalledWith('ROSE');
    expect(download.calls.mostRecent().args[1]).toBe('ROSE.pdf');
  });

  it('fusionne une image CIMA et un PDF rose dans le même fichier', async () => {
    await component.downloadProduction(component.filteredProductions[0], { stopPropagation() {} } as Event);
    const [blob] = download.calls.mostRecent().args;
    const pdf = await PDFDocument.load(await blob.arrayBuffer());
    expect(pdf.getPageCount()).toBe(2);
    expect(pdf.getPages()[1].getWidth()).toBe(120);
    expect(service.downloadPdf).toHaveBeenCalledWith('CIMA');
    expect(service.downloadPdf).toHaveBeenCalledWith('ROSE');
  });

  it('retrouve une rose par référence et exporte les résultats filtrés', async () => {
    component.searchTerm = 'rose';
    component.filterCertificates();
    expect(component.filteredProductions[0].data.certificates.length).toBe(1);
    await component.downloadAll();
    expect(service.downloadPdf).toHaveBeenCalledTimes(1);
    expect(service.downloadPdf).toHaveBeenCalledWith('ROSE');
  });

  it('ne télécharge aucun fichier partiel si la rose est indisponible', async () => {
    (service.downloadPdf as jasmine.Spy).and.returnValue(throwError(() => new Error('404')));
    await component.downloadAll();
    expect(download).not.toHaveBeenCalled();
    expect(component.showToast).toHaveBeenCalledWith('CERT_PDF.GROUP_ERROR', 'error');
    expect(component.downloadingAll).toBeFalse();
    expect(component.downloadingCount).toBe(0);
  });

  it('ne crée pas de rose pour une production qui n’en contient pas', () => {
    original[0].data.certificates[0].child_certificate = null;
    component.loadData();
    expect(component.totalCertificates).toBe(1);
  });
});
