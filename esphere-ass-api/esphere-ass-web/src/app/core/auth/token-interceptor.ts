import {
  HttpErrorResponse,
  HttpEvent,
  HttpHandlerFn,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, throwError } from 'rxjs';
import { catchError, filter, switchMap, take } from 'rxjs/operators';
import { AuthService } from './auth.service';
import { resolveActivePortal, PORTAL_LOGIN_ROUTES } from './portal-detector.util';
import { ProfilType } from '../../shared/enum/ProfilType';

// Partagé entre toutes les exécutions de l'intercepteur (singleton de fait)
let isRefreshing = false;
const refreshTokenSubject = new BehaviorSubject<string | null>(null);

/**
 * Intercepteur fonctionnel (Angular 18) — injecte le Bearer token du portail actif
 * et gère le refresh automatique sur 401 en redirigeant vers le bon portail.
 */
/** URLs à ne jamais intercepter (login, refresh, assets i18n…) */
const AUTH_URLS = ['/auth/login', '/auth/refresh', '/auth/logout', '/i18n/'];

export const tokenInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn
): Observable<HttpEvent<unknown>> => {
  const authService = inject(AuthService);
  const router      = inject(Router);

  // Ne pas intercepter les endpoints d'authentification ni les assets
  if (AUTH_URLS.some(url => req.url.includes(url))) {
    return next(req);
  }

  // Détermine le portail depuis l'URL courante du routeur ; si l'URL est ambiguë (ex: racine '/'),
  // se fie au dernier portail sur lequel l'utilisateur s'est authentifié plutôt que de défauter sur ESPHERE.
  const portal  = resolveActivePortal(router.url);
  const session = authService.getSessionForPortal(portal);

  let authReq = req;
  if (session?.token) {
    authReq = addToken(req, session.token);
  }

  return next(authReq).pipe(
    catchError((error: HttpErrorResponse) => {
      // Ne tenter le refresh que si une session active existe
      if (error.status === 401 && session?.token) {
        return handle401Error(authReq, next, authService, router, portal);
      }
      // Pas de session → redirection silencieuse vers la page de login
      if (error.status === 401) {
        const loginRoute = PORTAL_LOGIN_ROUTES[portal];
        router.navigate([loginRoute]);
      }
      return throwError(() => error);
    })
  );
};

function addToken(req: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
  return req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}

function handle401Error(
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
  authService: AuthService,
  router: Router,
  portal: ProfilType
): Observable<HttpEvent<unknown>> {
  const loginRoute = PORTAL_LOGIN_ROUTES[portal];

  if (!isRefreshing) {
    isRefreshing = true;
    refreshTokenSubject.next(null);

    return authService.refreshToken().pipe(
      switchMap(response => {
        isRefreshing = false;
        const token = response.data?.token ?? '';
        refreshTokenSubject.next(token);
        return next(addToken(req, token));
      }),
      catchError(err => {
        isRefreshing = false;
        authService.clearAuthData();
        router.navigate([loginRoute], { queryParams: { expired: 'true' } });
        return throwError(() => err);
      })
    );
  }

  return refreshTokenSubject.pipe(
    filter((token): token is string => token !== null),
    take(1),
    switchMap(token => next(addToken(req, token)))
  );
}
