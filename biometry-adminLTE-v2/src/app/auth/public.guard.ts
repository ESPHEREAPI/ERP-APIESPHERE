import { NavigationTraceService } from '../services/navigation-trace.service';
import { Injectable } from '@angular/core';
import { Router, CanActivate } from '@angular/router';
import { AuthService } from './auth.service';

@Injectable({ providedIn: 'root' })
export class PublicGuard implements CanActivate {
  constructor(private router: Router, private authService: AuthService, private trace: NavigationTraceService) {}

  canActivate(): boolean {
    if (this.authService.isLoggedIn()) {
      this.trace.cause('public-guard-home');
      this.router.navigate(['/public/admin/accueil']);
      return false;
    }
    return true;
  }
}
