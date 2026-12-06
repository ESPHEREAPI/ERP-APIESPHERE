import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { CertificateListComponent } from './certificate-list.component';
import { CertificateService } from '../../../core/services/certificate.service';

describe('Contract durations in the production list', () => {
  let component: CertificateListComponent;
  let fixture: ComponentFixture<CertificateListComponent>;
  let service: { getAllProductions: jasmine.Spy };
  const annual = () => ({ reference: 'CERT-A', police_number: 'POL-A', state: 'active',
    starts_at: '2026-03-17', ends_at: '2027-03-16' });
  const short = () => ({ reference: 'CERT-S', police_number: 'POL-S', state: 'active',
    starts_at: '2026-01-01', ends_at: '2026-06-30' });
  const production = (reference: string, ...certificates: any[]) => ({ data: {
    reference, certificates, quantity: certificates.length, channel: 'api',
    office: { name: 'OFFICE-TEST' }, formatted_created_at: '01/12/2026 08:30'
  } });
  beforeEach(async () => {
    service = { getAllProductions: jasmine.createSpy().and.returnValue(of([])) };
    await TestBed.configureTestingModule({ imports: [CertificateListComponent],
      providers: [provideRouter([]), provideTranslateService(), { provide: CertificateService, useValue: service }]
    }).compileComponents();
    fixture = TestBed.createComponent(CertificateListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });
  afterEach(() => fixture.destroy());

  it('distinguishes an anniversary-year, a shorter term and a longer term', () => {
    expect(component.getContractDuration(annual())).toEqual({ kind: 'annual', days: 365 });
    expect(component.getContractDuration({ ...annual(), ends_at: '2027-03-15' })).toEqual({ kind: 'short', days: 364 });
    expect(component.getContractDuration({ ...annual(), ends_at: '2027-03-17' })).toEqual({ kind: 'long', days: 366 });
    expect(component.getContractDuration(short())).toEqual({ kind: 'short', days: 181 });
  });
  it('recognizes full leap-year contracts rather than treating every 366 days as too long', () => {
    expect(component.getContractDuration({ starts_at: '2023-03-01', ends_at: '2024-02-29' }))
      .toEqual({ kind: 'annual', days: 366 });
    expect(component.getContractDuration({ starts_at: '2024-03-01', ends_at: '2025-02-28' }))
      .toEqual({ kind: 'annual', days: 365 });
    // Same clamped anniversary convention as the backend RC prorata calculator.
    expect(component.getContractDuration({ starts_at: '2024-02-29', ends_at: '2025-02-27' }))
      .toEqual({ kind: 'annual', days: 365 });
  });
  it('supports the ISO and French date formats returned by the certificate API', () => {
    expect(component.getContractDuration({ starts_at: '17/03/2026', ends_at: '16/03/2027' }).kind).toBe('annual');
    expect(component.getContractDuration({ startsAt: '2026-03-17', endsAt: '2027-03-16' }).kind).toBe('annual');
    expect(component.getContractDuration({ starts_at: '2026-03-29T23:00:00-05:00', ends_at: '2026-03-30T00:00:00+02:00' }))
      .toEqual({ kind: 'short', days: 2 });
  });
  it('does not invent a duration when dates are missing, reversed or invalid', () => {
    for (const cert of [{}, { starts_at: '2026-01-01' }, { starts_at: '2026-02-30', ends_at: '2027-02-28' },
      { starts_at: '2026-06-30', ends_at: '2026-01-01' }, { starts_at: '2026-13-01', ends_at: '2027-01-01' }]) {
      expect(component.getContractDuration(cert)).toEqual({ kind: 'unknown', days: null });
    }
    expect(component.getContractDuration({ starts_at: '2026-01-01', ends_at: '2026-01-01' }))
      .toEqual({ kind: 'short', days: 1 });
  });
  it('keeps separate duration counts in a mixed fleet and ignores nested pink cards', () => {
    const prod = production('MIX', { ...annual(), child_certificate: short() }, annual(), short(), {});
    expect(component.getDurationGroups(prod).map(group => [group.kind, group.count]))
      .toEqual([['annual', 2], ['short', 1], ['unknown', 1]]);
    expect(component.getDurationGroups(production('EMPTY'))[0].kind).toBe('unknown');
  });
  it('reports a day range when short contracts in the same production have different lengths', () => {
    const group = component.getDurationGroups(production('MIX', short(), { starts_at: '2026-01-01', ends_at: '2026-01-30' }))[0];
    expect(group.kind).toBe('short'); expect(group.minDays).toBe(30); expect(group.maxDays).toBe(181);
  });
  it('combines duration, state and search filters and resets the page', () => {
    component.productions = [production('ANNUAL', annual()), production('SHORT', short()),
      production('MIX', { ...annual(), police_number: 'POL-MIX' }, short())];
    component.currentPage = 4; component.durationFilter = 'short'; component.stateFilter = 'edited';
    component.filterProductions();
    expect(component.filteredProductions.map(p => p.data.reference)).toEqual(['SHORT', 'MIX']);
    expect(component.currentPage).toBe(1);
    component.searchTerm = 'pol-mix'; component.filterProductions();
    expect(component.filteredProductions.map(p => p.data.reference)).toEqual(['MIX']);
  });
  it('keeps the duration filter when refreshing the API response', () => {
    service.getAllProductions.and.returnValue(of([production('A', annual()), production('S', short())]));
    component.durationFilter = 'short'; component.loadProductions();
    expect(component.filteredProductions.map(p => p.data.reference)).toEqual(['S']);
  });
  it('renders translated badges, mixed counts and the real API creation date', async () => {
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('fr', { CERT_LIST: { DURATION: { ANNUAL: '1 an', SHORT: 'Moins d’un an', DAYS: '{{days}} jours' } } });
    translate.setTranslation('en', { CERT_LIST: { DURATION: { ANNUAL: '1 year', SHORT: 'Less than 1 year', DAYS: '{{days}} days' } } });
    component.productions = [production('MIX', annual(), short())]; component.filterProductions();
    translate.use('fr').subscribe(); fixture.detectChanges(); await fixture.whenStable(); fixture.detectChanges();
    let cell = fixture.nativeElement.querySelector('[data-testid="production-duration"]') as HTMLElement;
    expect(cell.textContent).toContain('1 an'); expect(cell.textContent).toContain('Moins d’un an');
    expect(cell.textContent).toContain('(1)'); expect(cell.textContent).toContain('181 jours');
    expect(fixture.nativeElement.textContent).toContain('01/12/2026 08:30');
    translate.use('en').subscribe(); fixture.detectChanges();
    cell = fixture.nativeElement.querySelector('[data-testid="production-duration"]');
    expect(cell.textContent).toContain('1 year'); expect(cell.textContent).toContain('Less than 1 year');
  });
  it('displays each certificates duration next to its dates in the details', () => {
    component.viewDetails(production('DETAIL', annual(), short())); fixture.detectChanges();
    const cells = fixture.nativeElement.querySelectorAll('[data-testid="certificate-duration"]');
    expect(cells.length).toBe(2);
    expect(cells[0].querySelector('.contract-duration-annual')).not.toBeNull();
    expect(cells[1].querySelector('.contract-duration-short')).not.toBeNull();
  });
});
