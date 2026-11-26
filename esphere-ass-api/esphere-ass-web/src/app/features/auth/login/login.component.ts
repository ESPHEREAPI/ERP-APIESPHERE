import { Component, OnInit, OnDestroy } from '@angular/core';
import { Router, ActivatedRoute } from '@angular/router';
import { CommonModule } from '@angular/common';
import { FormsModule, NgForm } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { ToastModule } from 'primeng/toast';
import { MessagesModule } from 'primeng/messages';
import { Subject, takeUntil, finalize } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { AuthResponse } from '../../../core/model/auth-response';
import { UserSession } from '../../../core/model/user-session';
import { ProfilType } from '../../../shared/enum/ProfilType';
import { TranslatePipe } from '@ngx-translate/core';
import { LanguageService, AppLang } from '../../../core/services/language.service';
import { ModulePermissionService } from '../../../core/services/module-permission.service';

interface LoginCredentials {
  username: string;
  password: string;
  remember: boolean;
}

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule, ToastModule, MessagesModule, TranslatePipe],
  templateUrl: './login.component.html',
  styleUrls: ['./login.component.css'],
  providers: [MessageService]
})
export class LoginComponent implements OnInit, OnDestroy {

  credentials: LoginCredentials = { username: '', password: '', remember: false };

  isLoading    = false;
  showPassword = false;
  currentYear  = new Date().getFullYear();
  returnUrl    = '/home';

  private readonly destroy$       = new Subject<void>();
  private readonly MAX_ATTEMPTS   = 3;
  private readonly LOCKOUT_MS     = 5 * 60 * 1_000; // 5 minutes
  private loginAttempts           = 0;

  get currentLang(): AppLang { return this.languageService.current; }

  constructor(
    private authService:             AuthService,
    private router:                  Router,
    private route:                   ActivatedRoute,
    private messageService:          MessageService,
    public  languageService:         LanguageService,
    private modulePermissionService: ModulePermissionService
  ) {
    // Déjà connecté en tant qu'utilisateur ESPHERE → rediriger directement
    if (this.authService.isLoggedInForPortal(ProfilType.ESPHERE)) {
      this.router.navigate(['/home']);
    }
  }

  ngOnInit(): void {
    this.returnUrl = this.route.snapshot.queryParams['returnUrl'] || '/home';
    this.checkLoginAttempts();
    this.messageService.clear();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  // ── Soumission ─────────────────────────────────────────────────────────────

  onLogin(form: NgForm): void {
    if (form.invalid || this.isLoading) {
      Object.keys(form.controls).forEach(k => form.controls[k].markAsTouched());
      return;
    }

    // Re-vérifier si le délai de verrouillage est expiré avant de bloquer
    this.checkLoginAttempts();

    if (this.isAccountLocked()) {
      this.showLockoutMessage();
      return;
    }

    this.performLogin();
  }

  private performLogin(): void {
    this.isLoading = true;
    this.messageService.clear();

    const { username, password } = this.credentials;

    this.authService.login(username.trim(), password, ProfilType.ESPHERE)
      .pipe(
        takeUntil(this.destroy$),
        finalize(() => { this.isLoading = false; })
      )
      .subscribe({
        next: (response: AuthResponse<UserSession>) => {
          if (response.success && response.data) {
            this.handleLoginSuccess(response.data);
          } else {
            this.showMessage('error', 'Échec de connexion', response.message || 'Erreur inconnue');
          }
        },
        error: (error) => {
          const code    = error.errorCode ?? error.error?.errorCode;
          const message = error.message   ?? error.error?.message ?? 'Erreur de connexion';

          const severity = (code === 'PASSWORD_GRACE' || code === 'PASSWORD_EXPIRED') ? 'warn' : 'error';
          const summary  = code === 'PASSWORD_EXPIRED' ? 'Mot de passe expiré'
                         : code === 'PASSWORD_GRACE'   ? 'Attention'
                         : 'Échec de connexion';

          this.showMessage(severity as 'error' | 'warn', summary, message);
          this.incrementAttempts();
          this.credentials.password = '';
        }
      });
  }

  private handleLoginSuccess(session: UserSession): void {
    const user = session.userDTO;

    if (!user) {
      this.showMessage('error', 'Erreur', 'Données utilisateur non valides');
      return;
    }

    if (user.echeck_connection === true) {
      this.showMessage('error', 'Compte bloqué', user.messageEcheck || 'Votre compte est temporairement bloqué');
      this.incrementAttempts();
      return;
    }

    this.resetAttempts();

    // Enrichir le profil (profilAgent, canEdit) depuis ZEN_INFOS_ADMIN_AGENCE
    this.authService.enrichProfileAfterLogin();

    // Charger les permissions Oracle en arrière-plan (sans bloquer la navigation)
    this.modulePermissionService.loadUserPermissions()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: perms => console.debug('Permissions chargées :', perms.length, 'modules'),
        error: ()  => { /* fallback profilAgent géré dans ModulePermissionService */ }
      });

    this.showMessage('success', 'Connexion réussie', 'Bienvenue !');

    setTimeout(() => this.router.navigateByUrl(this.returnUrl), 800);
  }

  // ── Toggle visibilité mot de passe ─────────────────────────────────────────

  togglePasswordVisibility(): void { this.showPassword = !this.showPassword; }

  // ── Verrouillage ───────────────────────────────────────────────────────────

  private checkLoginAttempts(): void {
    const attempts    = localStorage.getItem('loginAttempts');
    const lastAttempt = localStorage.getItem('lastLoginAttempt');

    if (attempts && lastAttempt) {
      this.loginAttempts = parseInt(attempts, 10);
      if (Date.now() - parseInt(lastAttempt, 10) > this.LOCKOUT_MS) {
        this.resetAttempts();
      }
    }
  }

  private incrementAttempts(): void {
    this.loginAttempts++;
    localStorage.setItem('loginAttempts',    this.loginAttempts.toString());
    localStorage.setItem('lastLoginAttempt', Date.now().toString());
  }

  private resetAttempts(): void {
    this.loginAttempts = 0;
    localStorage.removeItem('loginAttempts');
    localStorage.removeItem('lastLoginAttempt');
  }

  private isAccountLocked(): boolean {
    return this.loginAttempts >= this.MAX_ATTEMPTS;
  }

  private showLockoutMessage(): void {
    const elapsed   = Date.now() - parseInt(localStorage.getItem('lastLoginAttempt') || '0', 10);
    const remaining = Math.ceil((this.LOCKOUT_MS - elapsed) / 60_000);
    const minutes   = Math.max(1, remaining);
    this.showMessage('error', 'Compte temporairement verrouillé',
      `Trop de tentatives échouées. Réessayez dans ${minutes} minute(s).`);
  }

  // ── Toast ──────────────────────────────────────────────────────────────────

  private showMessage(severity: 'success' | 'error' | 'warn', summary: string, detail: string): void {
    this.messageService.add({ severity, summary, detail, life: 5000 });
  }
}
