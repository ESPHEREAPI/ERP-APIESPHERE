import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { ActiveModuleService } from '../../core/services/active-module.service';

const MODULE_META: Record<string, { title: string; icon: string }> = {
  admin:              { title: 'Administration',          icon: 'fas fa-cogs' },
  settings:           { title: 'Paramètres',              icon: 'fas fa-tools' },
  auto_insurance:     { title: 'Assurance Auto',          icon: 'fas fa-car' },
  ref_auto_insurance: { title: 'Référentiel Auto',        icon: 'fas fa-car-alt' },
  A_TIRD:             { title: 'TIRD / Flotte',           icon: 'fas fa-sync-alt' },
  adp_insurance:      { title: 'Assurance ADP',           icon: 'fas fa-shield-alt' },
  ref_adp_insurance:  { title: 'Référentiel ADP-Non Vie', icon: 'fas fa-layer-group' },
  ref_A_TIRD:         { title: 'Référentiel TIRD',        icon: 'fas fa-database' },
  insured_management: { title: 'Gestion des Assurés',     icon: 'fas fa-users' },
  ird_insurance:      { title: 'IRD',                     icon: 'fas fa-hospital' },
  transport:          { title: 'Transport',                icon: 'fas fa-truck' },
  credit_caution:     { title: 'Crédit & Caution',        icon: 'fas fa-credit-card' },
  agriculture:        { title: 'Agriculture',              icon: 'fas fa-seedling' },
  general_accounting: { title: 'Comptabilité Générale',   icon: 'fas fa-calculator' },
  agency_accounting:  { title: 'Comptabilité Agence',     icon: 'fas fa-balance-scale' },
  reporting:          { title: 'Reporting',                icon: 'fas fa-chart-bar' },
};

@Component({
  selector: 'app-under-construction',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="uc-root">

      <!-- Breadcrumb -->
      <div class="uc-breadcrumb">
        <span class="uc-bc-item" (click)="goHome()">
          <i class="fas fa-th-large"></i> Accueil
        </span>
        <i class="fas fa-chevron-right uc-bc-sep"></i>
        <span class="uc-bc-item" (click)="goModule()">
          {{ moduleTitle }}
        </span>
        <i class="fas fa-chevron-right uc-bc-sep"></i>
        <span class="uc-bc-current">{{ menuLabel }}</span>
      </div>

      <!-- Carte principale -->
      <div class="uc-card">
        <div class="uc-icon-wrap">
          <i class="fas fa-hard-hat"></i>
        </div>
        <h2 class="uc-title">En cours de construction</h2>
        <p class="uc-subtitle">
          La fonctionnalité <strong>{{ menuLabel }}</strong> est en cours de développement.<br>
          Elle sera disponible dans une prochaine version.
        </p>
        <div class="uc-progress">
          <div class="uc-progress-bar"></div>
        </div>
        <p class="uc-progress-label">Module en développement actif</p>
        <div class="uc-actions">
          <button class="uc-btn uc-btn-ghost" (click)="goModule()">
            <i class="fas fa-arrow-left mr-2"></i>Retour au module
          </button>
          <button class="uc-btn uc-btn-primary" (click)="goHome()">
            <i class="fas fa-th-large mr-2"></i>Accueil
          </button>
        </div>
      </div>

    </div>
  `,
  styles: [`
    .uc-root { padding: 1.5rem; max-width: 700px; margin: 0 auto; }

    .uc-breadcrumb {
      display: flex; align-items: center; gap: .5rem;
      font-size: .85rem; color: #6c757d; margin-bottom: 2rem;
    }
    .uc-bc-item { cursor: pointer; color: #2563a8; }
    .uc-bc-item:hover { text-decoration: underline; }
    .uc-bc-sep { font-size: .7rem; color: #adb5bd; }
    .uc-bc-current { color: #495057; font-weight: 600; }

    .uc-card {
      background: #fff; border-radius: 16px;
      box-shadow: 0 4px 24px rgba(0,0,0,.08);
      padding: 3rem 2rem; text-align: center;
      border-top: 4px solid #f0a500;
    }

    .uc-icon-wrap {
      width: 90px; height: 90px; border-radius: 50%;
      background: linear-gradient(135deg, #fef3c7, #fde68a);
      display: flex; align-items: center; justify-content: center;
      margin: 0 auto 1.5rem; font-size: 2.5rem; color: #d97706;
    }

    .uc-title { font-size: 1.6rem; font-weight: 700; color: #1e3a5f; margin-bottom: .75rem; }
    .uc-subtitle { color: #6c757d; font-size: .95rem; line-height: 1.6; margin-bottom: 1.5rem; }

    .uc-progress {
      height: 6px; background: #e9ecef; border-radius: 3px;
      margin: 0 auto 0.4rem; max-width: 300px; overflow: hidden;
    }
    .uc-progress-bar {
      height: 100%; width: 45%; border-radius: 3px;
      background: linear-gradient(90deg, #2563a8, #38bdf8);
      animation: progress-pulse 2s ease-in-out infinite alternate;
    }
    @keyframes progress-pulse {
      from { width: 35%; opacity: .7; }
      to   { width: 60%; opacity: 1; }
    }
    .uc-progress-label { font-size: .78rem; color: #adb5bd; margin-bottom: 2rem; }

    .uc-actions { display: flex; gap: 1rem; justify-content: center; flex-wrap: wrap; }

    .uc-btn {
      display: inline-flex; align-items: center;
      padding: .65rem 1.5rem; border-radius: 8px;
      font-weight: 600; font-size: .9rem; border: none; cursor: pointer; transition: all .2s;
    }
    .uc-btn-ghost {
      background: #f8f9fa; color: #495057; border: 1px solid #dee2e6;
    }
    .uc-btn-ghost:hover { background: #e9ecef; }
    .uc-btn-primary {
      background: linear-gradient(135deg, #1e3a5f, #2563a8); color: #fff;
      box-shadow: 0 2px 8px rgba(37,99,168,.3);
    }
    .uc-btn-primary:hover { transform: translateY(-1px); box-shadow: 0 4px 14px rgba(37,99,168,.4); }
  `]
})
export class UnderConstructionComponent implements OnInit {

  moduleCode  = '';
  itemCode    = '';
  menuLabel   = '';
  moduleTitle = '';

  constructor(
    private route:               ActivatedRoute,
    private router:              Router,
    private activeModuleService: ActiveModuleService
  ) {}

  ngOnInit(): void {
    this.moduleCode = this.route.snapshot.paramMap.get('code')     ?? '';
    this.itemCode   = this.route.snapshot.paramMap.get('itemCode') ?? '';

    // Restaurer le module actif si perdu (rechargement de page)
    let mod = this.activeModuleService.current;
    if (!mod && this.moduleCode) {
      const meta = MODULE_META[this.moduleCode];
      if (meta) {
        mod = { code: this.moduleCode, title: meta.title, icon: meta.icon };
        this.activeModuleService.set(mod);
      }
    }

    this.moduleTitle = mod?.title ?? this.moduleCode;

    // Récupérer le libellé du menu depuis activeModule.menus
    const menus = mod?.menus ?? [];
    const found = menus.find(m => m.codeModu === this.itemCode);
    this.menuLabel = found?.label ?? this.itemCode;
  }

  goModule(): void {
    this.router.navigate(['/module', this.moduleCode]);
  }

  goHome(): void {
    this.activeModuleService.clear();
    this.router.navigate(['/home']);
  }
}
