import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { catchError, map, Observable, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';
import { ProfilType } from '../../shared/enum/ProfilType';

/** Modules accessibles par profilAgent */
const PROFILE_MODULES: Record<string, string[]> = {
  ADMINISTRATEUR: [
    'auto_insurance', 'A_TIRD', 'adp_insurance', 'insured_management',
    'ird_insurance', 'transport', 'credit_caution', 'agriculture',
    'ref_auto_insurance', 'ref_A_TIRD', 'ref_adp_insurance',
    'general_accounting', 'agency_accounting', 'reporting', 'settings', 'admin',
  ],
  CHEF_BUREAU_DIRECT_SIEGE: [
    'auto_insurance', 'A_TIRD', 'adp_insurance', 'insured_management',
    'ird_insurance', 'transport', 'credit_caution', 'agriculture',
    'ref_auto_insurance', 'ref_A_TIRD', 'ref_adp_insurance',
    'general_accounting', 'agency_accounting', 'reporting', 'settings',
  ],
  CHEF_BUREAU_AGENT: [
    'auto_insurance', 'A_TIRD', 'adp_insurance', 'insured_management',
    'ird_insurance', 'transport', 'credit_caution', 'agriculture',
    'reporting', 'settings',
  ],
  // PRODUCTEUR est redirigé directement vers /certificates/validation — pas de modules
  PRODUCTEUR: [],
};

@Injectable({ providedIn: 'root' })
export class ModulePermissionService {

  constructor(private http: HttpClient, private authService: AuthService) {}

  /**
   * Vérifie si l'utilisateur ESPHERE connecté a accès à un module.
   * Priorité : permissions stockées (serveur) → droits par profilAgent (fallback).
   */
  hasModuleAccess(moduleCode: string): boolean {
    const session = this.authService.getSessionForPortal(ProfilType.ESPHERE);
    if (!session?.userDTO) return false;

    // Permissions chargées depuis le serveur (si disponibles)
    const stored = localStorage.getItem('userPermissions_esphere');
    if (stored) {
      try {
        const perms: string[] = JSON.parse(stored);
        return perms.includes(moduleCode);
      } catch { /* JSON corrompu → fallback */ }
    }

    // Fallback : droits par profilAgent
    const profil = session.profilAgent as string | undefined;
    const allowed = (profil && PROFILE_MODULES[profil]) ?? [];
    return allowed.includes(moduleCode);
  }

  /**
   * Charge les permissions depuis Oracle (MENU_PROFIL_USER + MENU_POSTE_TRAVAIL)
   * et les met en cache dans localStorage.
   * À appeler après le login.
   */
  loadUserPermissions(): Observable<string[]> {
    const session = this.authService.getSessionForPortal(ProfilType.ESPHERE);
    if (!session?.userDTO?.username) return throwError(() => new Error('Aucun utilisateur connecté'));

    const username = session.userDTO.username;

    return this.http.get<{ success: boolean; data: string[] }>(`/gateway-proxy/api/esphere-ass-microservice-admin/auth/modules/${username}`).pipe(
      map(response => {
        const perms: string[] = response?.data ?? [];
        localStorage.setItem('userPermissions_esphere', JSON.stringify(perms));
        return perms;
      }),
      catchError(err => {
        // En cas d'erreur réseau, on tombe sur le fallback profilAgent
        console.warn('Impossible de charger les permissions depuis Oracle, fallback profil :', err);
        return throwError(() => err);
      })
    );
  }

  /** Vide le cache de permissions (à appeler à la déconnexion) */
  clearPermissions(): void {
    localStorage.removeItem('userPermissions_esphere');
  }
}

// ── Utilitaire force mot de passe ─────────────────────────────────────────────
export class PasswordStrengthUtil {
  static calculateStrength(password: string): number {
    if (!password) return 0;
    let score = 0;
    if (password.length >= 8)          score += 25;
    if (password.length >= 12)         score += 25;
    if (/[a-z]/.test(password))        score += 10;
    if (/[A-Z]/.test(password))        score += 10;
    if (/[0-9]/.test(password))        score += 10;
    if (/[^A-Za-z0-9]/.test(password)) score += 20;
    return Math.min(score, 100);
  }

  static getStrengthText(score: number): string {
    if (score < 30) return 'Très faible';
    if (score < 50) return 'Faible';
    if (score < 70) return 'Moyen';
    if (score < 90) return 'Fort';
    return 'Très fort';
  }
}
