import { Injectable, OnDestroy } from '@angular/core';
import { Router, NavigationStart, NavigationEnd, NavigationCancel, NavigationError, NavigationSkipped, GuardsCheckEnd } from '@angular/router';
import { Subscription } from 'rxjs';

// Only fixed categories leave this boundary. Never retain raw URLs, messages,
// router state, DOM text, request/response bodies, headers or account details.
export function routeCategory(raw: string): string {
  try {
    const path = new URL(raw, 'https://diagnostic.invalid').pathname.replace(/^\/biometry(?=\/|$)/, '');
    const match = path.match(/^\/public\/admin\/(consultation|ordonnance|examen)(?:\/|$)/);
    if (match) {
      const tail = path.slice(match[0].length);
      return match[1] + (tail ? (tail.startsWith('ajouter/') ? ':add' : ':detail') : ':list');
    }
    if (path === '/public/admin/accueil') return 'home';
    if (path.startsWith('/public/admin/reporting/')) return 'reporting';
    if (path === '/login') return 'login';
    if (path === '/network-error') return 'network-error';
    if (path === '/error') return 'error';
    if (path === '/') return 'root';
  } catch { /* malformed input is never retained */ }
  return 'other';
}

export function apiCategory(raw: string): string {
  try {
    const path = new URL(raw, 'https://diagnostic.invalid').pathname;
    for (const group of ['auth', 'consultations', 'ordonnances', 'examens', 'prestations', 'validations', 'reporting', 'notifications', 'visites', 'prestataires', 'adherents']) {
      if (path === '/' + group || path.startsWith('/' + group + '/')) return group;
    }
  } catch { }
  return 'other';
}

type Cause = 'legacy-session-timer' | 'public-guard-home' | 'network-offline' | 'network-recovery' | 'token-expired';
type Entry = { at: string; event: string; page: string; navigation: number; online: boolean; [key: string]: string | number | boolean };

@Injectable({ providedIn: 'root' })
export class NavigationTraceService implements OnDestroy {
  private readonly entries: Entry[] = [];
  private readonly subscription: Subscription;
  private navigation = 0;
  private request = 0;
  private page = 'other';
  private readonly onlineListener = () => this.record('online');
  private readonly offlineListener = () => this.record('offline');
  private readonly clickListener = (event: MouseEvent) => {
    const target = event.target instanceof Element ? event.target.closest('a[href], [data-trace-route]') : null;
    if (!target) return;
    const route = target.getAttribute('data-trace-route') || target.getAttribute('href') || '';
    this.record('link-click', { target: routeCategory(route), trusted: event.isTrusted });
  };

  constructor(router: Router) {
    this.page = routeCategory(router.url);
    this.record('trace-start');
    this.subscription = router.events.subscribe(event => {
      if (event instanceof NavigationStart) {
        this.navigation = event.id;
        this.record('navigation-start', { target: routeCategory(event.url), trigger: event.navigationTrigger ?? 'unknown' });
      } else if (event instanceof NavigationEnd) {
        this.page = routeCategory(event.urlAfterRedirects);
        this.record('navigation-end', { id: event.id, target: this.page });
      } else if (event instanceof NavigationCancel || event instanceof NavigationSkipped) {
        this.record(event instanceof NavigationCancel ? 'navigation-cancel' : 'navigation-skipped', { id: event.id, code: event.code ?? -1 });
      } else if (event instanceof NavigationError) {
        this.record('navigation-error', { id: event.id });
      } else if (event instanceof GuardsCheckEnd) {
        this.record('guards-end', { id: event.id, allowed: event.shouldActivate });
      }
    });
    window.addEventListener('online', this.onlineListener);
    window.addEventListener('offline', this.offlineListener);
    document.addEventListener('click', this.clickListener, true);
  }

  cause(cause: Cause): void { this.record('redirect-request', { cause }); }

  beginRequest(): { request: number; navigation: number; page: string; started: number } {
    return { request: ++this.request, navigation: this.navigation, page: this.page, started: performance.now() };
  }

  httpFailure(context: ReturnType<NavigationTraceService['beginRequest']>, url: string, method: string, status: number, poll: boolean): void {
    this.record('http-error', {
      request: context.request, originNavigation: context.navigation, originPage: context.page,
      api: apiCategory(url), method: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'].includes(method) ? method : 'OTHER',
      status: Number.isInteger(status) && status >= 0 && status <= 599 ? status : -1,
      durationMs: Math.round(performance.now() - context.started), poll
    });
  }

  private record(event: string, fields: Record<string, string | number | boolean> = {}): void {
    this.entries.push({ at: new Date().toISOString(), event, page: this.page, navigation: this.navigation, online: navigator.onLine, ...fields });
    if (this.entries.length > 400) this.entries.shift();
  }

  snapshot(): string {
    return JSON.stringify({ version: 1, scope: 'current-tab-since-load', limit: 400, events: this.entries }, null, 2);
  }

  download(): void {
    const url = URL.createObjectURL(new Blob([this.snapshot()], { type: 'application/json' }));
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = 'biometry-navigation-diagnostic.json';
    anchor.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  ngOnDestroy(): void {
    this.subscription.unsubscribe();
    window.removeEventListener('online', this.onlineListener);
    window.removeEventListener('offline', this.offlineListener);
    document.removeEventListener('click', this.clickListener, true);
  }
}