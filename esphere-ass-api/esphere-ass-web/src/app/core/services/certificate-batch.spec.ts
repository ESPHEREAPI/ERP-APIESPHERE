import { of, throwError } from 'rxjs';
import { PDFDocument } from 'pdf-lib';
import { CertificateService } from './certificate.service';

describe('PDF de flotte complet', () => {
  let service: CertificateService;
  let blob: Blob;
  beforeEach(async () => {
    service = new CertificateService({} as any, {} as any);
    const pdf = await PDFDocument.create(); pdf.addPage([100,100]);
    blob = new Blob([await pdf.save()],{type:'application/pdf'});
  });
  it('fusionne les 500 documents et signale la progression', async () => {
    const get=spyOn(service,'downloadPdf').and.returnValue(of(blob));
    const progress=jasmine.createSpy();
    const certs=Array.from({length:500},(_,i)=>({reference:'R'+i,download_link:'link'+i}));
    const result=await service.buildCertificatesPdf(certs,progress);
    expect((await PDFDocument.load(await result.arrayBuffer())).getPageCount()).toBe(500);
    expect(get.calls.count()).toBe(500);
    expect(progress).toHaveBeenCalledWith(500);
  });
  it('refuse de produire un PDF incomplet si une référence est indisponible', async () => {
    spyOn(service,'downloadPdf').and.callFake(ref=>ref==='MISSING' ? throwError(()=>new Error('404')) : of(blob));
    await expectAsync(service.buildCertificatesPdf([{reference:'OK',download_link:'a'},{reference:'MISSING',download_link:'b'}]))
      .toBeRejectedWithError(/MISSING/);
  });
});
