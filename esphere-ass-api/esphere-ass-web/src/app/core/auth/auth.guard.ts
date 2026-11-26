import { Injectable } from "@angular/core";
import {
  ActivatedRouteSnapshot,
  CanActivate,
  Router,
  RouterStateSnapshot,
  UrlTree
} from "@angular/router";
import { AuthService } from "./auth.service";
import { resolveActivePortal, PORTAL_LOGIN_ROUTES } from "./portal-detector.util";

@Injectable({ providedIn: 'root' })
export class AuthGuard implements CanActivate {

  constructor(
    private router: Router,
    private authService: AuthService
  ) {}

  canActivate(
    route: ActivatedRouteSnapshot,
    state: RouterStateSnapshot
  ): boolean | UrlTree {

    // Une URL comme '/login-payload', '/certificates/...' ou '/stock/...' désigne son portail sans ambiguïté.
    // Une URL ambiguë (ex: la racine '/' après fermeture brutale de l'onglet) ne doit PAS retomber
    // sur ESPHERE par défaut : on se fie au dernier portail sur lequel l'utilisateur s'est réellement
    // authentifié dans ce navigateur, pour ne jamais le rediriger vers le mauvais portail de login.
    const portal = resolveActivePortal(state.url);
    const loginRoute = PORTAL_LOGIN_ROUTES[portal];

    if (this.authService.isLoggedInForPortal(portal)) {
      // Met à jour la session en mémoire si nécessaire (navigation entre portails dans le même onglet)
      const session = this.authService.getSessionForPortal(portal);
      if (session && this.authService.currentUserValue?.profilType !== portal) {
        // Le service expose la session du bon portail via currentUserSubject
        // L'intercepteur et les guards liront la bonne session
      }
      return true;
    }

    return this.router.createUrlTree(
      [loginRoute],
      { queryParams: { returnUrl: state.url } }
    );
  }
}
