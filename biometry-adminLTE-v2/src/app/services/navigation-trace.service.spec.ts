import { NavigationEnd, NavigationStart, Router } from '@angular/router';
import { Subject, throwError } from 'rxjs';
import { HttpErrorResponse, HttpHandler, HttpRequest } from '@angular/common/http';
import { NavigationTraceService, routeCategory } from './navigation-trace.service';
import { NavigationTraceInterceptor } from '../interceptors/navigation-trace.interceptor';

describe('Navigation diagnostics privacy and isolation', () => {
  let events: Subject<any>;
  let trace: NavigationTraceService;
  beforeEach(() => {
    events = new Subject();
    trace = new NavigationTraceService({ url: '/', events } as unknown as Router);
  });
  afterEach(() => trace.ngOnDestroy());

  it('categorizes every prestation without retaining identifiers', () => {
    for (const kind of ['consultation', 'ordonnance', 'examen']) {
      expect(routeCategory('/biometry/public/admin/' + kind)).toBe(kind + ':list');
      expect(routeCategory('/public/admin/' + kind + '/ajouter/PRIVATE?token=SECRET')).toBe(kind + ':add');
      events.next(new NavigationStart(1, '/public/admin/' + kind + '/PRIVATE?token=SECRET'));
      events.next(new NavigationEnd(1, '/PRIVATE', '/public/admin/' + kind + '/PRIVATE'));
    }
    expect(trace.snapshot()).not.toContain('PRIVATE');
    expect(trace.snapshot()).not.toContain('SECRET');
  });

  it('preserves the exact HTTP failure and original request', () => {
    const req = new HttpRequest('GET', '/consultations/PRIVATE?telephone=SECRET');
    const failure = new HttpErrorResponse({status: 503, error: {name: 'PRIVATE', token: 'SECRET'}});
    const handle = jasmine.createSpy().and.returnValue(throwError(() => failure));
    new NavigationTraceInterceptor(trace).intercept(req, {handle} as HttpHandler).subscribe({
      error: error => expect(error).toBe(failure)
    });
    expect(handle).toHaveBeenCalledOnceWith(req);
    const snapshot = trace.snapshot();
    expect(snapshot).toContain('503');
    expect(snapshot).not.toContain('PRIVATE');
    expect(snapshot).not.toContain('SECRET');
  });

  it('retains redirect causes in order and bounds the in-memory history', () => {
    trace.cause('legacy-session-timer');
    trace.cause('public-guard-home');
    let entries = JSON.parse(trace.snapshot()).events;
    expect(entries.slice(-2).map((e: any) => e.cause)).toEqual(['legacy-session-timer', 'public-guard-home']);
    for (let i = 0; i < 450; i++) events.next(new NavigationStart(i, '/login'));
    entries = JSON.parse(trace.snapshot()).events;
    expect(entries.length).toBe(400);
    expect(entries[399].navigation).toBe(449);
  });

  it('does not replace an HTTP failure if tracing itself fails', () => {
    spyOn(trace, 'httpFailure').and.throwError('trace failure');
    const failure = new HttpErrorResponse({status: 401});
    const handler = {handle: () => throwError(() => failure)} as HttpHandler;
    new NavigationTraceInterceptor(trace).intercept(new HttpRequest('GET', '/auth'), handler)
      .subscribe({error: error => expect(error).toBe(failure)});
  });
});
