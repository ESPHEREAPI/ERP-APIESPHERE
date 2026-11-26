import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PosteTravailService } from '../../../core/services/poste-travail.service';

interface DetailRow {
  codeInte: number | null;
  libeInte: string;
  codeBran: number | null;
  libeBran: string;
  codecate: number | null;
  libeCate: string;
  classeAssurance: string;
  stocAtte: string;
  valiAn: boolean;
  valiAv: boolean;
}

interface MenuRow {
  checked: boolean;
  codeBran: number | null;
  libeBran: string;
  codeMenu: string;
  libeMenu: string;
  codeModu: string;
  libeModu: string;
  codeOpti: string;
  libeOpti: string;
  codSouOp: string;
  libeSouOp: string;
}

@Component({
  selector: 'app-postes-travail',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `

<!-- ── Toast ─────────────────────────────────────────────────────────── -->
<div *ngIf="toast.show"
     [class]="'alert alert-' + toast.type + ' alert-dismissible fade show position-fixed'"
     style="top:1.25rem;right:1.25rem;z-index:9999;min-width:300px;box-shadow:0 4px 20px rgba(0,0,0,.18)">
  <i [class]="toast.type==='success' ? 'fas fa-check-circle mr-2' : 'fas fa-exclamation-circle mr-2'"></i>
  {{ toast.msg }}
  <button type="button" class="close" (click)="toast.show=false"><span>&times;</span></button>
</div>

<!-- ── Content Header ─────────────────────────────────────────────────── -->
<div class="content-header">
  <div class="container-fluid">
    <div class="row mb-2">
      <div class="col-sm-6">
        <h1 class="m-0">
          <i class="fas fa-desktop text-primary mr-2"></i>
          Postes de Travail
        </h1>
      </div>
      <div class="col-sm-6">
        <ol class="breadcrumb float-sm-right">
          <li class="breadcrumb-item"><a href="#">Accueil</a></li>
          <li class="breadcrumb-item">Administration</li>
          <li class="breadcrumb-item active">Postes de travail</li>
        </ol>
      </div>
    </div>
  </div>
</div>

<!-- ── Overlay chargement ──────────────────────────────────────────────── -->
<div *ngIf="loading" style="position:fixed;inset:0;background:rgba(255,255,255,.6);z-index:2000;display:flex;align-items:center;justify-content:center;backdrop-filter:blur(2px)">
  <div class="text-center">
    <div class="spinner-border text-primary" style="width:3rem;height:3rem"></div>
    <div class="mt-2 font-weight-bold text-primary" style="font-size:.9rem">Chargement en cours…</div>
  </div>
</div>

<!-- ── Dropdown autocomplete flottant ─────────────────────────────────── -->
<div *ngIf="acDropdown.visible"
     (click)="fermerDropdown()"
     style="position:fixed;inset:0;z-index:3000">
</div>
<div *ngIf="acDropdown.visible"
     style="position:fixed;z-index:3001;background:#fff;border:1px solid #ced4da;border-radius:4px;box-shadow:0 4px 16px rgba(0,0,0,.15);max-height:200px;overflow-y:auto;"
     [style.top.px]="acDropdown.top"
     [style.left.px]="acDropdown.left"
     [style.width.px]="acDropdown.width">
  <div *ngFor="let item of acDropdown.items"
       class="px-2 py-1"
       style="cursor:pointer;font-size:.8rem;border-bottom:1px solid #f0f0f0"
       (mousedown)="$event.preventDefault(); choisirDropdown(item)"
       onmouseover="this.style.background='#e8f4fd'" onmouseout="this.style.background=''">
    <span class="badge badge-primary mr-1" style="font-size:.7rem">{{ item.code }}</span>
    <span>{{ item.libe }}</span>
  </div>
</div>

<!-- ── Main Content ───────────────────────────────────────────────────── -->
<section class="content" (click)="fermerDropdown()">
  <div class="container-fluid">

    <!-- ══ Card Utilisateur ══════════════════════════════════════════════ -->
    <div class="card card-outline card-primary shadow-sm mb-3">
      <div class="card-header py-2">
        <h3 class="card-title"><i class="fas fa-user mr-2"></i>Utilisateur</h3>
        <div class="card-tools">
          <button class="btn btn-danger btn-sm px-3" (click)="openModalCreation()">
            <i class="fas fa-bolt mr-1"></i>Génération
          </button>
        </div>
      </div>
      <div class="card-body pb-2">

        <!-- Ligne 1 -->
        <div class="row align-items-center mb-2">
          <div class="col-auto">
            <label class="col-form-label col-form-label-sm font-weight-bold">Utilisateur</label>
          </div>
          <div class="col-auto">
            <div class="input-group input-group-sm" style="width:160px">
              <input type="text" class="form-control text-uppercase font-weight-bold"
                     [class.border-warning]="isNewUser"
                     [(ngModel)]="nomUtil"
                     (keydown.enter)="chargerUtilisateur()"
                     (blur)="chargerUtilisateur()"
                     placeholder="NOM UTIL.">
              <div class="input-group-append">
                <button class="btn btn-success" type="button" (click)="openModalCreation()"
                        [disabled]="nomUtil && etatUtilisateur !== 'NOUVEAU'"
                        [title]="nomUtil && etatUtilisateur !== 'NOUVEAU' ? 'Le compte Oracle existe déjà — pas de re-création possible' : 'Créer'">
                  <i class="fas fa-plus"></i>
                </button>
              </div>
            </div>
            <span *ngIf="etatUtilisateur==='NOUVEAU'" class="badge badge-warning ml-2" style="font-size:.75rem;vertical-align:middle">
              <i class="fas fa-user-plus mr-1"></i>NOUVEAU
            </span>
            <span *ngIf="etatUtilisateur==='OPEN'" class="badge badge-success ml-2" style="font-size:.75rem;vertical-align:middle">
              <i class="fas fa-check mr-1"></i>EXISTANT (OPEN)
            </span>
            <span *ngIf="etatUtilisateur==='BLOQUE'" class="badge badge-danger ml-2" style="font-size:.75rem;vertical-align:middle">
              <i class="fas fa-lock mr-1"></i>BLOQUÉ ({{ oracleStatus }})
            </span>
            <span *ngIf="etatUtilisateur==='ORACLE_ORPHELIN'" class="badge ml-2" style="font-size:.75rem;vertical-align:middle;background:#e0a500;color:#fff">
              <i class="fas fa-exclamation-triangle mr-1"></i>Compte Oracle existant ({{ oracleStatus }}) — config. manquante
            </span>
            <span *ngIf="etatUtilisateur==='ORACLE_MANQUANT'" class="badge badge-secondary ml-2" style="font-size:.75rem;vertical-align:middle">
              <i class="fas fa-question-circle mr-1"></i>Poste configuré — compte Oracle introuvable
            </span>
            <button *ngIf="compteBloque" class="btn btn-warning btn-sm ml-2 py-0 px-2" style="font-size:.75rem"
                    (click)="ouvrirModalDebloquer()" title="Débloquer / réinitialiser le mot de passe Oracle">
              <i class="fas fa-unlock mr-1"></i>Débloquer
            </button>
          </div>

          <div class="col-auto ml-3">
            <label class="col-form-label col-form-label-sm font-weight-bold" [class.text-danger]="poste.codeinte==null">
              Intermédiaire <span class="text-danger">*</span>
            </label>
          </div>
          <div class="col-auto">
            <input type="number" class="form-control form-control-sm" style="width:70px"
                   [class.is-invalid]="poste.codeinte==null"
                   [(ngModel)]="poste.codeinte" placeholder="Code" required
                   (focus)="ouvrirDropdown($event,'posteCodeInte',-1)"
                   (input)="ouvrirDropdown($event,'posteCodeInte',-1)">
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm bg-light" style="width:220px"
                   [(ngModel)]="poste.libeInte" readonly placeholder="Libellé">
          </div>

          <div class="col-auto ml-auto">
            <button class="btn btn-secondary btn-sm mr-2" (click)="voirConnectes()">
              <i class="fas fa-circle text-success mr-1" style="font-size:.6rem"></i>Connectés
            </button>
            <button class="btn btn-secondary btn-sm" (click)="openModalCopieDroits()">
              <i class="fas fa-copy mr-1"></i>Copie droits
            </button>
          </div>
        </div>

        <!-- Ligne 2 -->
        <div class="row align-items-center mb-2">
          <div class="col-auto">
            <label class="col-form-label col-form-label-sm font-weight-bold" style="min-width:170px">
              Nom Complet Utilisateur
            </label>
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm" style="width:240px"
                   [(ngModel)]="poste.noefpotr">
          </div>

          <div class="col-auto ml-3">
            <label class="col-form-label col-form-label-sm font-weight-bold" [class.text-warning]="poste.codpropr==null" title="Recommandé mais pas obligatoire pour la connexion">
              Profil Principal
            </label>
          </div>
          <div class="col-auto">
            <input type="number" class="form-control form-control-sm" style="width:70px"
                   [(ngModel)]="poste.codpropr" (change)="onProfilChange()" placeholder="Code"
                   (focus)="ouvrirDropdown($event,'posteCodpropr',-1)"
                   (input)="ouvrirDropdown($event,'posteCodpropr',-1)">
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm bg-light" style="width:220px"
                   [(ngModel)]="poste.libeProf" readonly placeholder="Libellé">
          </div>
        </div>

        <!-- Ligne 3 -->
        <div class="row align-items-center mb-2">
          <div class="col-auto">
            <label class="col-form-label col-form-label-sm font-weight-bold" style="min-width:170px">Entité</label>
          </div>
          <div class="col-auto">
            <input type="number" class="form-control form-control-sm" style="width:70px"
                   [(ngModel)]="poste.entigest" placeholder="Code">
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm bg-light" style="width:240px"
                   [(ngModel)]="poste.libeEnti" readonly>
          </div>

          <div class="col-auto ml-3">
            <label class="col-form-label col-form-label-sm font-weight-bold">Entité Sinistre</label>
          </div>
          <div class="col-auto">
            <input type="number" class="form-control form-control-sm" style="width:70px"
                   [(ngModel)]="poste.intgessi" placeholder="Code">
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm bg-light" style="width:220px"
                   [(ngModel)]="poste.libeEntiSin" readonly>
          </div>
        </div>

        <!-- Ligne 4 -->
        <div class="row align-items-center">
          <div class="col-auto">
            <label class="col-form-label col-form-label-sm font-weight-bold" style="min-width:170px">
              Chemin Word
            </label>
          </div>
          <div class="col-auto">
            <input type="text" class="form-control form-control-sm" style="width:340px"
                   [(ngModel)]="poste.chemword">
          </div>
        </div>

      </div>
    </div>

    <!-- ══ Card Onglets ═══════════════════════════════════════════════════ -->
    <div class="card card-outline card-primary shadow-sm">
      <div class="card-header p-0 border-bottom-0">
        <ul class="nav nav-tabs" style="border-bottom:none">
          <li class="nav-item">
            <a class="nav-link" [class.active]="activeTab==='produits'" (click)="switchTab('produits')" href="javascript:void(0)">
              <i class="fas fa-boxes mr-1"></i>Intermédiaires et Produits
            </a>
          </li>
          <li class="nav-item">
            <a class="nav-link" [class.active]="activeTab==='profiles'" (click)="switchTab('profiles')" href="javascript:void(0)">
              <i class="fas fa-id-badge mr-1"></i>Profiles
            </a>
          </li>
          <li class="nav-item">
            <a class="nav-link" [class.active]="activeTab==='menus'" (click)="switchTab('menus')" href="javascript:void(0)">
              <i class="fas fa-bars mr-1"></i>Accès aux menus
            </a>
          </li>
          <li class="nav-item">
            <a class="nav-link" [class.active]="activeTab==='autorisations'" (click)="switchTab('autorisations')" href="javascript:void(0)">
              <i class="fas fa-shield-alt mr-1"></i>Autres Autorisations
            </a>
          </li>
        </ul>
      </div>

      <div class="card-body">

        <!-- ─────────────────────────────────────────────────────────────── -->
        <!-- ONGLET 1 : Intermédiaires et Produits                          -->
        <!-- ─────────────────────────────────────────────────────────────── -->
        <div *ngIf="activeTab==='produits'">
          <div class="table-responsive" style="max-height:380px;overflow-y:auto">
            <table class="table table-sm table-bordered table-hover mb-0" style="font-size:.8rem">
              <thead class="thead-light" style="position:sticky;top:0;z-index:1">
                <tr>
                  <th colspan="2" style="width:160px;text-align:center">Intermédiaires</th>
                  <th colspan="2" style="text-align:center">Branche</th>
                  <th colspan="2" style="text-align:center">Catégorie</th>
                  <th style="width:110px">Classe Assurance</th>
                  <th style="width:130px">Stock Document</th>
                  <th class="text-center text-primary" style="width:70px">Valider A.N</th>
                  <th class="text-center text-primary" style="width:70px">Valider Aven</th>
                </tr>
              </thead>
              <tbody>
                <tr *ngFor="let row of detailRows; let i=index"
                    [class.table-warning]="i===detailEditIdx">
                  <!-- Intermédiaire code -->
                  <td style="width:55px;background:#fffde7">
                    <input type="number" class="form-control form-control-sm border-0 p-0 bg-transparent"
                           [(ngModel)]="row.codeInte"
                           (focus)="detailEditIdx=i; ouvrirDropdown($event,'codeInte',i)"
                           (input)="ouvrirDropdown($event,'codeInte',i)"
                           style="width:50px">
                  </td>
                  <!-- Intermédiaire libellé -->
                  <td style="background:#fffde7">
                    <small class="text-muted">{{ row.libeInte }}</small>
                  </td>
                  <!-- Branche : code + libellé -->
                  <td style="width:40px">
                    <input type="number" class="form-control form-control-sm border-0 p-0"
                           [(ngModel)]="row.codeBran" (change)="onBrancheChange(row)"
                           (focus)="ouvrirDropdown($event,'codeBran',i)"
                           (input)="ouvrirDropdown($event,'codeBran',i)"
                           style="width:35px">
                  </td>
                  <td style="width:160px">
                    <small class="text-muted">{{ row.libeBran }}</small>
                  </td>
                  <!-- Catégorie : code + libellé -->
                  <td style="width:40px;background:#fffde7">
                    <input type="number" class="form-control form-control-sm border-0 p-0 bg-transparent"
                           [(ngModel)]="row.codecate"
                           (focus)="ouvrirDropdown($event,'codecate',i)"
                           (input)="ouvrirDropdown($event,'codecate',i)"
                           style="width:35px">
                  </td>
                  <td>
                    <small class="text-muted">{{ row.libeCate }}</small>
                  </td>
                  <!-- Classe Assurance -->
                  <td>
                    <select class="form-control form-control-sm border-0 p-0"
                            [(ngModel)]="row.classeAssurance">
                      <option value="Classic">Classic</option>
                      <option value="Premium">Premium</option>
                    </select>
                  </td>
                  <!-- Stock Document (coloré) -->
                  <td>
                    <select class="form-control form-control-sm border-0 p-0 font-weight-bold"
                            [(ngModel)]="row.stocAtte"
                            [style.background]="row.stocAtte==='C' ? '#ffb3c1' : (row.stocAtte ? '#90ee90' : '')"
                            [style.color]="row.stocAtte==='C' ? '#7b0020' : (row.stocAtte ? '#1a5c1a' : '')">
                      <option value="">-- Aucune --</option>
                      <option value="N">Aucune</option>
                      <option value="C">Consommation</option>
                      <option value="R">Retour</option>
                      <option value="S">Stock</option>
                    </select>
                  </td>
                  <td class="text-center"><input type="checkbox" [(ngModel)]="row.valiAn"></td>
                  <td class="text-center"><input type="checkbox" [(ngModel)]="row.valiAv"></td>
                </tr>
                <!-- lignes vides -->
                <tr *ngFor="let _ of emptyDetailRows" class="bg-light">
                  <td style="background:#f5f5e8"><input type="number" class="form-control form-control-sm border-0 p-0 bg-transparent"
                             (focus)="addDetailRow()" style="width:50px"></td>
                  <td style="background:#f5f5e8"></td>
                  <td></td><td></td>
                  <td style="background:#f5f5e8"></td><td></td>
                  <td></td><td></td>
                  <td class="text-center"><input type="checkbox" disabled></td>
                  <td class="text-center"><input type="checkbox" disabled></td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="d-flex justify-content-between align-items-center mt-3">
            <button class="btn btn-secondary btn-sm" (click)="copieProduits()">
              <i class="fas fa-clone mr-1"></i>Copie Produits - Inte.
            </button>
            <button class="btn btn-primary btn-sm px-4" (click)="saveDetails()" [disabled]="saving">
              <i class="fas fa-save mr-1"></i>{{ saving ? 'Enregistrement...' : 'Enregistrer' }}
            </button>
          </div>
        </div>

        <!-- ─────────────────────────────────────────────────────────────── -->
        <!-- ONGLET 2 : Profiles                                            -->
        <!-- ─────────────────────────────────────────────────────────────── -->
        <div *ngIf="activeTab==='profiles'">
          <div style="max-height:400px;overflow-y:auto;max-width:500px">
            <table class="table table-sm table-bordered table-hover mb-0" style="font-size:.8rem">
              <thead class="thead-light" style="position:sticky;top:0;z-index:1">
                <tr><th style="width:80px">Code</th><th>Profil</th></tr>
              </thead>
              <tbody>
                <tr *ngFor="let p of profils"
                    [class.table-primary]="poste.codpropr === p.code"
                    (click)="selectProfil(p)" style="cursor:pointer">
                  <td>
                    <span class="badge"
                          [class.badge-primary]="poste.codpropr===p.code"
                          [class.badge-secondary]="poste.codpropr!==p.code">
                      {{ p.code }}
                    </span>
                  </td>
                  <td [class.font-weight-bold]="poste.codpropr===p.code">{{ p.libe }}</td>
                </tr>
                <tr *ngFor="let _ of emptyProfilRows" class="bg-light">
                  <td><span class="badge badge-light">&nbsp;&nbsp;&nbsp;</span></td>
                  <td></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <!-- ─────────────────────────────────────────────────────────────── -->
        <!-- ONGLET 3 : Accès aux menus                                     -->
        <!-- ─────────────────────────────────────────────────────────────── -->
        <div *ngIf="activeTab==='menus'">
          <div class="table-responsive" style="max-height:380px;overflow-y:auto">
            <table class="table table-sm table-bordered table-hover mb-0" style="font-size:.8rem">
              <thead class="thead-light" style="position:sticky;top:0;z-index:1">
                <tr>
                  <th class="text-center" style="width:35px"></th>
                  <th style="width:120px">Branche</th>
                  <th style="width:140px">Menu</th>
                  <th style="width:140px">Module</th>
                  <th>Option</th>
                  <th style="width:130px">Sous Option</th>
                </tr>
              </thead>
              <tbody>
                <tr *ngFor="let row of menuRows; let i=index">
                  <td class="text-center"><input type="checkbox" [(ngModel)]="row.checked"></td>
                  <td>
                    <div class="d-flex align-items-center" style="gap:4px">
                      <input type="number" class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.codeBran"
                             [class.bg-info]="row.codeBran" style="width:40px"
                             (focus)="ouvrirDropdown($event,'menuCodeBran',i)"
                             (input)="ouvrirDropdown($event,'menuCodeBran',i)">
                      <small class="text-muted text-nowrap">{{ row.libeBran }}</small>
                    </div>
                  </td>
                  <td>
                    <div class="d-flex align-items-center" style="gap:4px">
                      <input class="form-control form-control-sm border-0 p-0 bg-info"
                             [(ngModel)]="row.codeMenu" style="width:30px" readonly>
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.libeMenu" style="width:90px" readonly>
                    </div>
                  </td>
                  <td>
                    <div class="d-flex align-items-center" style="gap:4px">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.codeModu" style="width:30px"
                             (focus)="ouvrirDropdown($event,'menuCodeModu',i)"
                             (input)="ouvrirDropdown($event,'menuCodeModu',i)">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.libeModu" style="width:90px" readonly>
                    </div>
                  </td>
                  <td>
                    <div class="d-flex align-items-center" style="gap:4px">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.codeOpti" style="width:30px"
                             (focus)="ouvrirDropdown($event,'menuCodeOpti',i)"
                             (input)="ouvrirDropdown($event,'menuCodeOpti',i)">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.libeOpti" readonly>
                    </div>
                  </td>
                  <td>
                    <div class="d-flex align-items-center" style="gap:4px">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.codSouOp" style="width:30px"
                             (focus)="ouvrirDropdown($event,'menuCodSouOp',i)"
                             (input)="ouvrirDropdown($event,'menuCodSouOp',i)">
                      <input class="form-control form-control-sm border-0 p-0"
                             [(ngModel)]="row.libeSouOp" style="width:80px" readonly>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="d-flex justify-content-end mt-3">
            <button class="btn btn-primary btn-sm px-4" (click)="saveMenus()" [disabled]="saving">
              <i class="fas fa-save mr-1"></i>{{ saving ? 'Enregistrement...' : 'Enregistrer' }}
            </button>
          </div>
        </div>

        <!-- ─────────────────────────────────────────────────────────────── -->
        <!-- ONGLET 4 : Autres Autorisations                                -->
        <!-- ─────────────────────────────────────────────────────────────── -->
        <div *ngIf="activeTab==='autorisations'">

          <!-- Cadre extérieur "Autorisations supplémentaires" -->
          <fieldset class="border rounded p-3 mb-3" style="border-color:#ccc !important">
            <legend class="w-auto px-2" style="font-size:.82rem;font-weight:600;color:#555">
              Autorisations supplémentaires
            </legend>

            <!-- Production + Sinistre côte à côte -->
            <div class="row mb-3">

              <!-- Section Production -->
              <div class="col-md-6">
                <fieldset class="border rounded p-2 h-100" style="border-color:#e0a500 !important">
                  <legend class="w-auto px-2" style="font-size:.8rem;font-weight:700;color:#c87000">
                    Production
                  </legend>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Initial A Editer / Attestation</label>
                    <div class="col-sm-5 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:58px" [(ngModel)]="poste.fixerecu">
                      <input type="text"   class="form-control form-control-sm" [(ngModel)]="poste.nomimpat">
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Niveau de visibilite Assure/police</label>
                    <div class="col-sm-5">
                      <input type="number" class="form-control form-control-sm" style="width:70px" [(ngModel)]="poste.nivvisdo">
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Contrôle Impression Attestation ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagCtrimpat"></div>
                  </div>
                  <div class="form-group row mb-2 align-items-center">
                    <div class="col-sm-7"></div>
                    <div class="col-sm-5">
                      <button class="btn btn-default btn-sm border">
                        <i class="fas fa-sliders-h mr-1"></i>Param. Autorisation
                      </button>
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Forçage imp. Attestation</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagFlagfoia"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Codification Assuré à la validation ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagAucrasva"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Accès Zones Attestation Provisoire. ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagAczoatpr"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Forcage Dévalidation - Si Affectation Att.?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagFordevat"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Droit de Mise A Jours du Stock Document ?</label>
                    <div class="col-sm-5">
                      <select class="form-control form-control-sm font-weight-bold"
                              [(ngModel)]="poste.flagstoc"
                              [style.background]="poste.flagstoc==='T' ? '#ff69b4' : (poste.flagstoc==='I' ? '#ffa500' : '')"
                              [style.color]="(poste.flagstoc==='T' || poste.flagstoc==='I') ? '#fff' : ''">
                        <option value="">-- Aucun --</option>
                        <option value="T">Tous</option>
                        <option value="I">Individuel</option>
                        <option value="O">Oui</option>
                        <option value="N">Non</option>
                      </select>
                    </div>
                  </div>
                </fieldset>
              </div>

              <!-- Section Sinistre -->
              <div class="col-md-6">
                <fieldset class="border rounded p-2 h-100" style="border-color:#17a2b8 !important">
                  <legend class="w-auto px-2" style="font-size:.8rem;font-weight:700;color:#117a8b">
                    Sinistre
                  </legend>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Ouverture Dossier dans Suivi Sinistre ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagOusisusi"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Suivi Sinistre ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagSuivsini"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Validation des Règlements Techniques ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagValtecre"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Validation des Règlements Comptables ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagValcomre"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Forçage Intermédiaire Règlement ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagForintre"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-8 col-form-label col-form-label-sm">Accès à la Saisie du Bord. Emission ?</label>
                    <div class="col-sm-4"><input type="checkbox" class="mt-1" [(ngModel)]="flagAutaccbe"></div>
                  </div>
                </fieldset>
              </div>

            </div>

            <!-- Section Encaissement / Règlement -->
            <fieldset class="border rounded p-2" style="border-color:#28a745 !important">
              <legend class="w-auto px-2" style="font-size:.8rem;font-weight:700;color:#1e7e34">
                Encaissement / Règlement
              </legend>
              <div class="row">
                <!-- Colonne gauche -->
                <div class="col-md-4">
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Sufixe des Reçus</label>
                    <div class="col-sm-5"><input type="text" class="form-control form-control-sm" style="width:80px" [(ngModel)]="poste.abreuser"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Taux Enca. Autorisé / Commission</label>
                    <div class="col-sm-5"><input type="number" class="form-control form-control-sm" step="0.01" [(ngModel)]="poste.tauencco"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Modification Mt Dépense-Recette ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Saisie Reçus Techniques ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagRecutech"></div>
                  </div>
                  <!-- Agence Enca + Entité Comptable -->
                  <div class="form-group row mb-1 align-items-center mt-2">
                    <label class="col-sm-4 col-form-label col-form-label-sm">Agence Enca.</label>
                    <div class="col-sm-8 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:70px" [(ngModel)]="poste.agenenca">
                      <input type="text" class="form-control form-control-sm bg-light" readonly [value]="poste.libeAgenEnca ?? ''">
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-4 col-form-label col-form-label-sm">Entité Comptable</label>
                    <div class="col-sm-8 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:70px" [(ngModel)]="poste.sitecomp">
                      <input type="text" class="form-control form-control-sm bg-light" readonly [value]="poste.libeSiteComp ?? ''">
                    </div>
                  </div>
                </div>
                <!-- Colonne milieu -->
                <div class="col-md-4">
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Forçage Agence Encais. ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagForinteq"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Autoriser Rapprochement ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagAutocomp"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Dévalider Rapprochement ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1" [(ngModel)]="flagDevarapp"></div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-7 col-form-label col-form-label-sm">Autoriser Reprise FC ?</label>
                    <div class="col-sm-5"><input type="checkbox" class="mt-1"></div>
                  </div>
                </div>
                <!-- Colonne droite : caisses + Niveau Autorisation -->
                <div class="col-md-4">
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-5 col-form-label col-form-label-sm">Caisse Recette</label>
                    <div class="col-sm-7 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:55px" [(ngModel)]="poste.caisrece">
                      <input type="text" class="form-control form-control-sm bg-light" readonly>
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-5 col-form-label col-form-label-sm">Caisse Dépense</label>
                    <div class="col-sm-7 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:55px" [(ngModel)]="poste.caisdepe">
                      <input type="text" class="form-control form-control-sm bg-light" readonly>
                    </div>
                  </div>
                  <div class="form-group row mb-1 align-items-center">
                    <label class="col-sm-5 col-form-label col-form-label-sm">Caisse Chèque</label>
                    <div class="col-sm-7 d-flex" style="gap:4px">
                      <input type="number" class="form-control form-control-sm" style="width:55px" [(ngModel)]="poste.caischeq">
                      <input type="text" class="form-control form-control-sm bg-light" readonly>
                    </div>
                  </div>
                  <!-- Niveau Autorisation -->
                  <fieldset class="border rounded p-2 mt-2" style="border-color:#aaa !important">
                    <legend class="w-auto px-2" style="font-size:.78rem;font-weight:600;color:#555">
                      Niveau Autorisation
                    </legend>
                    <div class="d-flex align-items-center" style="gap:8px">
                      <label class="col-form-label col-form-label-sm mb-0">Cpte Général</label>
                      <input type="number" class="form-control form-control-sm" style="width:80px">
                    </div>
                  </fieldset>
                </div>
              </div>
            </fieldset>

          </fieldset>

          <div class="d-flex justify-content-end align-items-center mt-2" style="gap:.75rem">
            <small *ngIf="poste.codeinte==null" class="text-danger">
              <i class="fas fa-exclamation-triangle mr-1"></i>Intermédiaire obligatoire avant d'enregistrer
            </small>
            <small *ngIf="poste.codeinte!=null && poste.codpropr==null" class="text-warning">
              <i class="fas fa-info-circle mr-1"></i>Profil Principal non renseigné
            </small>
            <button class="btn btn-primary btn-sm px-4" (click)="savePoste()" [disabled]="saving || poste.codeinte==null">
              <i class="fas fa-save mr-1"></i>{{ saving ? 'Enregistrement...' : 'Enregistrer' }}
            </button>
          </div>
        </div>

      </div>
    </div>

  </div>
</section>

<!-- ══════════════════════════════════════════════════════════════════════ -->
<!-- MODAL : Création Utilisateur Oracle                                   -->
<!-- ══════════════════════════════════════════════════════════════════════ -->
<div class="modal fade show d-block" tabindex="-1" *ngIf="showModalCreation"
     style="background:rgba(0,0,0,.45)">
  <div class="modal-dialog modal-dialog-centered" style="max-width:420px">
    <div class="modal-content shadow-lg">
      <div class="modal-header bg-primary text-white py-2">
        <h5 class="modal-title"><i class="fas fa-user-plus mr-2"></i>Création Utilisateur</h5>
        <button type="button" class="close text-white" (click)="closeModalCreation()">
          <span>&times;</span>
        </button>
      </div>
      <div class="modal-body py-3">
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Nom Utilisateur</label>
          <div class="col-sm-7">
            <input type="text" class="form-control form-control-sm text-uppercase font-weight-bold"
                   [(ngModel)]="creation.username">
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Mot de Passe</label>
          <div class="col-sm-7">
            <input type="password" class="form-control form-control-sm" [(ngModel)]="creation.password">
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Confirmer Mot de Passe</label>
          <div class="col-sm-7">
            <input type="password" class="form-control form-control-sm" [(ngModel)]="creation.confirmPassword">
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Tablespace par Défaut</label>
          <div class="col-sm-7">
            <select class="form-control form-control-sm" [(ngModel)]="creation.tablespace">
              <option value="">-- Choisir --</option>
              <option *ngFor="let ts of tablespaces" [value]="ts">{{ ts }}</option>
            </select>
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Tablespace Temporaire</label>
          <div class="col-sm-7">
            <select class="form-control form-control-sm" [(ngModel)]="creation.tempTablespace">
              <option value="">-- Choisir --</option>
              <option *ngFor="let ts of tablespaces" [value]="ts">{{ ts }}</option>
            </select>
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Profil Oracle</label>
          <div class="col-sm-7">
            <select class="form-control form-control-sm" [(ngModel)]="creation.profil">
              <option *ngFor="let p of oracleProfils" [value]="p">{{ p }}</option>
            </select>
          </div>
        </div>
        <div class="form-group row mb-1">
          <label class="col-sm-8 col-form-label col-form-label-sm">Possibilité Création Utilisateurs</label>
          <div class="col-sm-4"><input type="checkbox" class="mt-2" [(ngModel)]="creation.possibiliteCreation"></div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-8 col-form-label col-form-label-sm">Utilisateur Transfert</label>
          <div class="col-sm-4"><input type="checkbox" class="mt-2" [(ngModel)]="creation.utilisateurTransfert"></div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Status</label>
          <div class="col-sm-7">
            <input type="text" class="form-control form-control-sm bg-light font-weight-bold" value="OPEN" readonly>
          </div>
        </div>
        <div class="d-flex align-items-center" style="gap:2rem">
          <div class="d-flex align-items-center" style="gap:.5rem">
            <span class="text-primary font-weight-bold" style="font-size:.82rem">Débloquer</span>
            <input type="checkbox" [(ngModel)]="creation.debloquer">
          </div>
          <div class="d-flex align-items-center" style="gap:.5rem">
            <span class="text-danger font-weight-bold" style="font-size:.82rem">Bloquer</span>
            <input type="checkbox" [(ngModel)]="creation.bloquer">
          </div>
        </div>
        <div *ngIf="creationError" class="alert alert-danger alert-sm mt-2 py-1 mb-0" style="font-size:.8rem">
          <i class="fas fa-exclamation-triangle mr-1"></i>{{ creationError }}
        </div>
      </div>
      <div class="modal-footer py-2">
        <button type="button" class="btn btn-secondary btn-sm" (click)="closeModalCreation()">Annuler</button>
        <button type="button" class="btn btn-primary btn-sm px-4" (click)="confirmerCreation()" [disabled]="creationLoading">
          <span *ngIf="creationLoading" class="spinner-border spinner-border-sm mr-1"></span>
          {{ creationLoading ? 'Création...' : 'OK' }}
        </button>
      </div>
    </div>
  </div>
</div>

<!-- ══════════════════════════════════════════════════════════════════════ -->
<!-- MODAL : Débloquer / Réinitialiser un compte Oracle existant           -->
<!-- ══════════════════════════════════════════════════════════════════════ -->
<div class="modal fade show d-block" tabindex="-1" *ngIf="showModalDebloquer"
     style="background:rgba(0,0,0,.45)">
  <div class="modal-dialog modal-dialog-centered" style="max-width:400px">
    <div class="modal-content shadow-lg">
      <div class="modal-header bg-warning py-2">
        <h5 class="modal-title"><i class="fas fa-unlock mr-2"></i>Débloquer le compte Oracle</h5>
        <button type="button" class="close" (click)="closeModalDebloquer()">
          <span>&times;</span>
        </button>
      </div>
      <div class="modal-body py-3">
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Utilisateur</label>
          <div class="col-sm-7">
            <input type="text" class="form-control form-control-sm bg-light font-weight-bold text-uppercase"
                   [value]="nomUtil" readonly>
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Statut actuel</label>
          <div class="col-sm-7">
            <span class="badge badge-danger" style="font-size:.8rem">{{ oracleStatus }}</span>
          </div>
        </div>
        <div *ngIf="oracleStatus && oracleStatus.includes('EXPIRED')" class="alert alert-info py-1 px-2 mb-2" style="font-size:.78rem">
          <i class="fas fa-info-circle mr-1"></i>Mot de passe expiré : un nouveau mot de passe est obligatoire pour rouvrir le compte.
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">
            Nouveau Mot de Passe{{ oracleStatus && oracleStatus.includes('EXPIRED') ? ' *' : ' (optionnel)' }}
          </label>
          <div class="col-sm-7">
            <input type="password" class="form-control form-control-sm" [(ngModel)]="debloquer.newPassword">
          </div>
        </div>
        <div class="form-group row mb-2">
          <label class="col-sm-5 col-form-label col-form-label-sm">Confirmer</label>
          <div class="col-sm-7">
            <input type="password" class="form-control form-control-sm" [(ngModel)]="debloquer.confirmPassword">
          </div>
        </div>
        <div *ngIf="debloquerError" class="alert alert-danger alert-sm mt-2 py-1 mb-0" style="font-size:.8rem">
          <i class="fas fa-exclamation-triangle mr-1"></i>{{ debloquerError }}
        </div>
      </div>
      <div class="modal-footer py-2">
        <button type="button" class="btn btn-secondary btn-sm" (click)="closeModalDebloquer()" [disabled]="debloquerLoading">Annuler</button>
        <button type="button" class="btn btn-warning btn-sm px-4" (click)="confirmerDeblocage()" [disabled]="debloquerLoading">
          <span *ngIf="debloquerLoading" class="spinner-border spinner-border-sm mr-1"></span>
          {{ debloquerLoading ? 'Déblocage...' : 'Débloquer' }}
        </button>
      </div>
    </div>
  </div>
</div>

<!-- MODAL : Connectés -->
<div class="modal fade show d-block" tabindex="-1" *ngIf="showModalConnectes"
     style="background:rgba(0,0,0,.45)" (click)="showModalConnectes=false">
  <div class="modal-dialog modal-lg modal-dialog-centered modal-dialog-scrollable" (click)="$event.stopPropagation()">
    <div class="modal-content shadow-lg">
      <div class="modal-header bg-success text-white py-2">
        <h5 class="modal-title"><i class="fas fa-users mr-2"></i>Utilisateurs Connectés
          <span class="badge badge-light text-success ml-2">{{ connectesFiltres.length }}</span>
        </h5>
        <button type="button" class="close text-white" (click)="showModalConnectes=false"><span>&times;</span></button>
      </div>
      <!-- Barre de recherche -->
      <div class="modal-body py-2 px-3 border-bottom">
        <div class="input-group input-group-sm">
          <div class="input-group-prepend"><span class="input-group-text"><i class="fas fa-search"></i></span></div>
          <input type="text" class="form-control" placeholder="Rechercher un utilisateur ou statut…"
                 [(ngModel)]="connectesSearch" (click)="$event.stopPropagation()">
          <div class="input-group-append" *ngIf="connectesSearch">
            <button class="btn btn-outline-secondary" (click)="connectesSearch=''"><i class="fas fa-times"></i></button>
          </div>
        </div>
        <small class="text-muted" style="font-size:.75rem">
          <i class="fas fa-info-circle mr-1"></i>Double-cliquez sur un utilisateur bloqué/expiré pour le modifier
        </small>
      </div>
      <!-- Table -->
      <div class="modal-body p-0" style="max-height:400px;overflow-y:auto">
        <table class="table table-sm table-hover mb-0" style="font-size:.82rem">
          <thead class="thead-light" style="position:sticky;top:0;z-index:1">
            <tr>
              <th>Utilisateur</th>
              <th style="width:160px">Statut</th>
            </tr>
          </thead>
          <tbody>
            <tr *ngFor="let u of connectesFiltres"
                [class.table-warning]="connecteSelectionne===u"
                [class.table-danger]="(u['ACCOUNT_STATUS']||'').includes('LOCKED')||(u['ACCOUNT_STATUS']||'').includes('EXPIRED')"
                style="cursor:pointer"
                (click)="selectionnerConnecte(u)"
                (dblclick)="ouvrirModificationConnecte(u)">
              <td>
                <i class="fas fa-circle mr-1" style="font-size:.6rem"
                   [class.text-success]="u['ACCOUNT_STATUS']==='OPEN'"
                   [class.text-danger]="(u['ACCOUNT_STATUS']||'').includes('LOCKED')"
                   [class.text-warning]="(u['ACCOUNT_STATUS']||'').includes('EXPIRED')"></i>
                {{ u['USERNAME'] }}
              </td>
              <td>
                <span class="badge"
                      [class.badge-success]="u['ACCOUNT_STATUS']==='OPEN'"
                      [class.badge-danger]="(u['ACCOUNT_STATUS']||'').includes('LOCKED')"
                      [class.badge-warning]="(u['ACCOUNT_STATUS']||'').includes('EXPIRED')"
                      [class.badge-secondary]="u['ACCOUNT_STATUS']!=='OPEN'&&!(u['ACCOUNT_STATUS']||'').includes('LOCKED')&&!(u['ACCOUNT_STATUS']||'').includes('EXPIRED')">
                  {{ u['ACCOUNT_STATUS'] }}
                </span>
              </td>
            </tr>
            <tr *ngIf="!connectesFiltres.length">
              <td colspan="2" class="text-center text-muted py-3">Aucun résultat</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="modal-footer py-2 d-flex justify-content-between align-items-center">
        <div>
          <button *ngIf="connecteSelectionne && isBloque"
                  type="button" class="btn btn-warning btn-sm"
                  (click)="ouvrirModificationConnecte(connecteSelectionne)">
            <i class="fas fa-unlock mr-1"></i>Modifier / Débloquer
          </button>
          <small *ngIf="connecteSelectionne && !isBloque" class="text-muted">
            <i class="fas fa-check-circle text-success mr-1"></i>{{ connecteSelectionne['USERNAME'] }} — compte actif
          </small>
        </div>
        <button type="button" class="btn btn-secondary btn-sm" (click)="showModalConnectes=false">Fermer</button>
      </div>
    </div>
  </div>
</div>

<!-- MODAL : Copie Droits -->
<div class="modal fade show d-block" tabindex="-1" *ngIf="showModalCopieDroits"
     style="background:rgba(0,0,0,.45)" (click)="showModalCopieDroits=false">
  <div class="modal-dialog modal-dialog-centered" style="max-width:480px" (click)="$event.stopPropagation()">
    <div class="modal-content shadow-lg">
      <div class="modal-header bg-info text-white py-2">
        <h5 class="modal-title"><i class="fas fa-copy mr-2"></i>Copie de Droits</h5>
        <button type="button" class="close text-white" (click)="showModalCopieDroits=false"><span>&times;</span></button>
      </div>
      <div class="modal-body">

        <!-- Vers (cible) -->
        <div class="form-group row mb-3">
          <label class="col-sm-4 col-form-label col-form-label-sm font-weight-bold">Vers (cible)</label>
          <div class="col-sm-8">
            <input type="text" class="form-control form-control-sm bg-light font-weight-bold text-uppercase"
                   [value]="nomUtil" readonly>
          </div>
        </div>

        <!-- Copier depuis : filtre + liste -->
        <div class="form-group mb-1">
          <label class="col-form-label col-form-label-sm font-weight-bold">Copier depuis</label>
          <!-- Barre de recherche -->
          <div class="input-group input-group-sm mb-1">
            <div class="input-group-prepend"><span class="input-group-text"><i class="fas fa-search"></i></span></div>
            <input type="text" class="form-control" placeholder="Filtrer les utilisateurs…"
                   [(ngModel)]="copieDroitsSearch" (click)="$event.stopPropagation()">
            <div class="input-group-append" *ngIf="copieDroitsSearch">
              <button class="btn btn-outline-secondary" type="button" (click)="copieDroitsSearch=''">
                <i class="fas fa-times"></i>
              </button>
            </div>
          </div>
          <!-- Sélection en cours -->
          <div *ngIf="copieDroitsSource" class="alert alert-info py-1 px-2 mb-1" style="font-size:.8rem">
            <i class="fas fa-user mr-1"></i>Sélectionné : <strong>{{ copieDroitsSource }}</strong>
          </div>
          <!-- Liste filtrée -->
          <div style="max-height:220px;overflow-y:auto;border:1px solid #ced4da;border-radius:4px">
            <div *ngFor="let u of utilisateursFiltres"
                 class="px-2 py-1"
                 [class.bg-info]="copieDroitsSource===u.nomUtil"
                 [class.text-white]="copieDroitsSource===u.nomUtil"
                 style="cursor:pointer;font-size:.82rem;border-bottom:1px solid #f0f0f0"
                 (click)="copieDroitsSource=u.nomUtil"
                 onmouseover="if(!this.classList.contains('bg-info')) this.style.background='#e8f4fd'"
                 onmouseout="if(!this.classList.contains('bg-info')) this.style.background=''">
              <i class="fas fa-user mr-1" style="font-size:.7rem"></i>{{ u.nomUtil }}
            </div>
            <div *ngIf="!utilisateursFiltres.length" class="text-center text-muted py-2" style="font-size:.8rem">
              Aucun résultat
            </div>
          </div>
          <small class="text-muted" style="font-size:.75rem">
            {{ utilisateursFiltres.length }} utilisateur(s) — cliquez pour sélectionner
          </small>
        </div>
      </div>
      <div class="modal-footer py-2">
        <button type="button" class="btn btn-secondary btn-sm" (click)="showModalCopieDroits=false" [disabled]="copieDroitsLoading">Annuler</button>
        <button type="button" class="btn btn-info btn-sm text-white px-4"
                (click)="confirmerCopieDroits()"
                [disabled]="copieDroitsLoading || !copieDroitsSource">
          <span *ngIf="copieDroitsLoading" class="spinner-border spinner-border-sm mr-1"></span>
          <i *ngIf="!copieDroitsLoading" class="fas fa-copy mr-1"></i>
          {{ copieDroitsLoading ? 'Copie en cours…' : 'Copier' }}
        </button>
      </div>
    </div>
  </div>
</div>
  `,
  styles: [`
    :host { font-size: .82rem; }
    .nav-tabs .nav-link { font-size: .82rem; padding: .4rem .9rem; }
    .nav-tabs .nav-link.active { font-weight: 600; }
    table input[type=checkbox] { width: 16px; height: 16px; cursor: pointer; }
    .form-group.row { margin-bottom: .25rem !important; }
    .col-form-label-sm { font-size: .8rem; }
    .card-title.text-sm { font-size: .85rem; }
  `]
})
export class PostesTravailComponent implements OnInit {

  activeTab = 'produits';
  nomUtil = '';
  saving = false;
  loading = false;
  isNewUser = false;

  // ── Statut bidirectionnel Oracle × POSTE_TRAVAIL ─────────────────────
  // etatUtilisateur : 'NOUVEAU' | 'OPEN' | 'BLOQUE' | 'ORACLE_ORPHELIN' | 'ORACLE_MANQUANT'
  etatUtilisateur = '';
  oracleStatus: string | null = null;

  // ── Autocomplete dropdowns ──────────────────────────────────────────
  acDropdown: { visible: boolean; items: any[]; top: number; left: number; width: number; field: string; rowIdx: number } =
    { visible: false, items: [], top: 0, left: 0, width: 200, field: '', rowIdx: -1 };

  // ── Recherche connectés ─────────────────────────────────────────────
  connectesSearch = '';
  connecteSelectionne: any = null;

  poste: any = {};

  detailRows: DetailRow[] = [];
  detailEditIdx = -1;

  profils: any[] = [];
  menuRows: MenuRow[] = [];
  branches: any[] = [];
  intermediaires: any[] = [];
  categories: any[] = [];
  tablespaces: string[] = [];
  oracleProfils: string[] = [];
  tousUtilisateurs: any[] = [];

  flagCtrimpat = false; flagFlagfoia = false; flagAucrasva = false;
  flagAczoatpr = false; flagFordevat = false; flagOusisusi = false;
  flagSuivsini = false; flagValtecre = false; flagValcomre = false;
  flagForintre = false; flagAutaccbe = false; flagForinteq = false;
  flagAutocomp = false; flagDevarapp = false; flagRecutech = false;

  showModalCreation    = false;
  showModalConnectes   = false;
  showModalCopieDroits = false;
  creationLoading    = false;
  copieDroitsLoading = false;
  creationError      = '';
  connectes: any[] = [];
  copieDroitsSource  = '';
  copieDroitsSearch  = '';

  creation: any = {
    username: '', password: '', confirmPassword: '',
    tablespace: '', tempTablespace: '', profil: 'DEFAULT',
    possibiliteCreation: false, utilisateurTransfert: false,
    debloquer: false, bloquer: false
  };

  // ── Modale Déblocage / réinitialisation compte Oracle existant ──────
  showModalDebloquer = false;
  debloquerLoading   = false;
  debloquerError     = '';
  debloquer: any = { newPassword: '', confirmPassword: '' };

  toast = { show: false, msg: '', type: 'success' };

  get compteBloque(): boolean {
    return !!this.nomUtil && !!this.oracleStatus &&
      (this.oracleStatus.includes('LOCKED') || this.oracleStatus.includes('EXPIRED'));
  }

  get emptyDetailRows(): any[] {
    return new Array(Math.max(0, 5 - (this.detailRows.length % 5 || 5)));
  }

  get emptyProfilRows(): any[] {
    return new Array(Math.max(0, 8 - (this.profils.length % 8 || 8)));
  }

  constructor(private svc: PosteTravailService) {}

  ngOnInit(): void {
    this.svc.getProfils().subscribe((r: any) => this.profils = r?.data ?? []);
    this.svc.getBranches().subscribe((r: any) => this.branches = r?.data ?? []);
    this.svc.getIntermediaires().subscribe((r: any) => this.intermediaires = r?.data ?? []);
    this.svc.getCategories().subscribe((r: any) => this.categories = r?.data ?? []);
    this.svc.getTablespaces().subscribe((r: any) => this.tablespaces = r?.data ?? []);
    this.svc.getOracleProfils().subscribe((r: any) => this.oracleProfils = r?.data ?? ['DEFAULT']);
    this.svc.findAll().subscribe((r: any) => this.tousUtilisateurs = r?.data ?? []);
  }

  switchTab(tab: string): void {
    this.activeTab = tab;
    if (!this.nomUtil || this.isNewUser) return;
    if (tab === 'produits') this.chargerDetails();
    if (tab === 'menus')    this.chargerMenus();
  }

  // ── Chargement utilisateur : vérifie Oracle ET POSTE_TRAVAIL avant de
  // décider NOUVEAU / OPEN / BLOQUE / compte Oracle orphelin ──────────
  chargerUtilisateur(): void {
    const u = this.nomUtil.trim().toUpperCase();
    if (!u) return;
    this.nomUtil = u;
    this.reinitialiserFormulaire();
    this.loading = true;

    this.svc.getStatut(u).subscribe({
      next: (rs: any) => {
        const statut = rs?.data ?? {};
        this.etatUtilisateur = statut.etat ?? 'NOUVEAU';
        this.oracleStatus = statut.oracleStatus ?? null;
        // isNewUser reflète l'absence de ligne POSTE_TRAVAIL (POST vs PUT),
        // pas seulement l'état Oracle : un compte Oracle orphelin (ADMINBIO)
        // n'a pas non plus de ligne POSTE_TRAVAIL → doit aussi passer par save() (POST).
        this.isNewUser = !statut.posteTravailExists;

        if (!statut.posteTravailExists) {
          this.loading = false;
          this.poste = { nomUtil: u };
          this.syncFlagsFromPoste();
          if (this.etatUtilisateur === 'ORACLE_ORPHELIN') {
            this.notify(
              'Compte Oracle "' + u + '" existant (' + this.oracleStatus + ') mais aucune configuration Poste de Travail — complétez le formulaire puis enregistrez',
              'warning'
            );
          } else {
            this.notify('Nouvel utilisateur ' + u + ' — remplissez le formulaire puis enregistrez', 'info');
          }
          return;
        }

        this.svc.findByNomUtil(u).subscribe({
          next: (r: any) => {
            this.loading = false;
            if (r?.success && r?.data) {
              this.poste = r.data;
              this.syncFlagsFromPoste();
              this.chargerDetails();
              this.chargerMenus();
              this.notify('Utilisateur chargé : ' + u, 'success');
            }
          },
          error: () => { this.loading = false; this.notify('Erreur lors du chargement', 'danger'); }
        });
      },
      error: () => { this.loading = false; this.notify('Erreur lors de la vérification du statut', 'danger'); }
    });
  }

  // ── Reset complet du formulaire (avant chaque recherche) ────────────
  private reinitialiserFormulaire(): void {
    this.poste = {};
    this.detailRows = [];
    this.menuRows = [];
    this.isNewUser = false;
    this.etatUtilisateur = '';
    this.oracleStatus = null;
    this.syncFlagsFromPoste();
  }

  chargerDetails(): void {
    if (!this.nomUtil || this.isNewUser) return;
    this.svc.getDetails(this.nomUtil).subscribe((r: any) => {
      this.detailRows = (r?.data ?? []).map((d: any) => ({
        codeInte:        d.codeInte,
        libeInte:        d.libeInte  ?? '',   // ← renvoyé par le backend
        codeBran:        d.codeBran,
        libeBran:        d.libeBran  ?? '',
        codecate:        d.codecate,
        libeCate:        d.libeCate  ?? '',
        classeAssurance: 'Classic',
        stocAtte:        d.stocAtte  ?? '',
        valiAn:          d.valiAn === 'O',
        valiAv:          d.valiAv === 'O'
      }));
    });
  }

  chargerMenus(): void {
    if (!this.nomUtil || this.isNewUser) return;
    this.svc.getMenus(this.nomUtil).subscribe((r: any) => {
      this.menuRows = (r?.data ?? []).map((m: any) => ({
        checked:  false,
        codeBran: m.codeBran, libeBran: m.libeBran ?? '',
        codeMenu: m.codeMenu ?? '', libeMenu: m.libeMenu ?? '',
        codeModu: m.codeModu ?? '', libeModu: m.libeModu ?? '',
        codeOpti: m.codeOpti ?? '', libeOpti: m.libeOpti ?? '',
        codSouOp: m.codSouOp ?? '', libeSouOp: m.libeSouOp ?? ''
      }));
    });
  }

  addDetailRow(): void {
    this.detailRows.push({
      codeInte: null, libeInte: '', codeBran: null, libeBran: '',
      codecate: null, libeCate: '', classeAssurance: 'Classic',
      stocAtte: '', valiAn: true, valiAv: true
    });
    this.detailEditIdx = this.detailRows.length - 1;
  }

  onBrancheChange(row: DetailRow): void {
    const b = this.branches.find((br: any) => br.code === row.codeBran);
    row.libeBran = b?.libe ?? '';
  }

  saveDetails(): void {
    if (!this.nomUtil) { this.notify('Veuillez d\'abord saisir un nom d\'utilisateur', 'warning'); return; }
    if (this.isNewUser) {
      this.notify('Enregistrez d\'abord le poste de travail (onglet Autres Autorisations)', 'warning');
      return;
    }
    this.saving = true;
    const rows = this.detailRows.filter(d => d.codeBran).map(d => ({
      codeInte: d.codeInte, codeBran: d.codeBran, codecate: d.codecate,
      stocAtte: d.stocAtte || null,
      valiAn: d.valiAn ? 'O' : 'N', valiAv: d.valiAv ? 'O' : 'N'
    }));
    // Persiste d'abord les champs du bloc "Utilisateur" (Nom Complet, Profil...) —
    // sinon des modifications faites là-haut avant de cliquer ici seraient perdues.
    this.persistPoste().subscribe({
      next: () => {
        this.svc.saveDetails(this.nomUtil, rows).subscribe({
          next: () => { this.saving = false; this.notify('Intermédiaires et produits enregistrés', 'success'); },
          error: () => { this.saving = false; this.notify('Erreur lors de l\'enregistrement', 'danger'); }
        });
      },
      error: (e: any) => {
        this.saving = false;
        this.notify('Erreur : ' + (e?.error?.message ?? 'Enregistrement du poste impossible'), 'danger');
      }
    });
  }

  saveMenus(): void {
    if (!this.nomUtil) { this.notify('Veuillez d\'abord saisir un nom d\'utilisateur', 'warning'); return; }
    if (this.isNewUser) {
      this.notify('Enregistrez d\'abord le poste de travail (onglet Autres Autorisations)', 'warning');
      return;
    }
    this.saving = true;
    const rows = this.menuRows.filter(m => m.codeMenu).map(m => ({
      codeBran: m.codeBran, codeMenu: m.codeMenu,
      codeModu: m.codeModu || null, codeOpti: m.codeOpti || null, codSouOp: m.codSouOp || null
    }));
    // Persiste d'abord les champs du bloc "Utilisateur" (Nom Complet, Profil...) —
    // sinon des modifications faites là-haut avant de cliquer ici seraient perdues.
    this.persistPoste().subscribe({
      next: () => {
        this.svc.saveMenus(this.nomUtil, rows).subscribe({
          next: () => { this.saving = false; this.notify('Accès aux menus enregistrés', 'success'); },
          error: () => { this.saving = false; this.notify('Erreur lors de l\'enregistrement', 'danger'); }
        });
      },
      error: (e: any) => {
        this.saving = false;
        this.notify('Erreur : ' + (e?.error?.message ?? 'Enregistrement du poste impossible'), 'danger');
      }
    });
  }

  // ── Enregistrement du poste principal : POST (nouveau) ou PUT (existant)
  // Seul Intermédiaire est bloquant : requis par buildSession() (OracleAuthService)
  // pour résoudre l'Intermediaire au moment du login — sans ça la connexion échoue
  // plus tard avec un message générique, bien après la saisie. Profil Principal
  // n'est PAS utilisé par buildSession() et peut légitimement être vide (ex: la
  // source d'une copie de droits peut elle-même n'avoir aucun profil configuré) —
  // donc on ne bloque pas dessus, seulement Intermédiaire. Vérifier null/undefined
  // explicitement : 0 est un code Intermédiaire valide (ex: siège), pas "vide".
  savePoste(): void {
    if (!this.nomUtil) { this.notify('Veuillez d\'abord saisir un nom d\'utilisateur', 'warning'); return; }
    if (this.poste.codeinte == null) {
      this.notify('Le champ Intermédiaire est obligatoire — veuillez le renseigner avant d\'enregistrer', 'warning');
      return;
    }
    this.saving = true;
    this.persistPoste().subscribe({
      next: () => {
        this.saving = false;
        if (this.isNewUser) {
          this.isNewUser = false;  // maintenant il existe en base
          this.etatUtilisateur = this.oracleStatus === 'OPEN' ? 'OPEN' : (this.etatUtilisateur || 'OPEN');
          this.notify('Poste de travail créé pour ' + this.nomUtil + ' — vous pouvez saisir les détails et menus', 'success');
        } else {
          this.notify('Autorisations enregistrées', 'success');
        }
      },
      error: (e: any) => {
        this.saving = false;
        this.notify('Erreur : ' + (e?.error?.message ?? 'Enregistrement impossible'), 'danger');
      }
    });
  }

  // Sauvegarde silencieuse du bloc "Utilisateur" (Intermédiaire, Nom Complet, Profil
  // Principal, etc.) — POST si nouveau, PUT sinon. Appelée par savePoste() ET par
  // saveDetails()/saveMenus(), pour que N'IMPORTE QUEL bouton "Enregistrer" persiste
  // aussi ces champs : avant ce correctif, remplir Nom Complet/Profil en haut puis
  // cliquer "Enregistrer" sur l'onglet Produits ou Menus perdait silencieusement ces
  // deux champs, puisque chaque onglet n'appelait que son propre endpoint.
  private persistPoste() {
    this.syncFlagsToPoste();
    this.poste.nomUtil = this.nomUtil;
    return this.isNewUser
      ? this.svc.save(this.poste)                  // POST — création
      : this.svc.update(this.nomUtil, this.poste); // PUT — mise à jour
  }

  selectProfil(p: any): void {
    this.poste.codpropr = p.code;
    this.poste.libeProf = p.libe;
    this.chargerMenusDuProfil(p.code);
  }

  onProfilChange(): void {
    const p = this.profils.find((pr: any) => pr.code == this.poste.codpropr);
    this.poste.libeProf = p?.libe ?? '';
    if (this.poste.codpropr != null) {
      this.chargerMenusDuProfil(this.poste.codpropr);
    }
  }

  // Choisir un Profil Principal (saisie manuelle ou clic dans l'onglet "Profiles")
  // recharge l'onglet "Accès aux menus" avec les droits hérités de ce profil
  // (MENU_PROFIL_USER), en remplaçant le contenu actuel — cohérent avec le fait que
  // le Profil Principal détermine les droits par défaut de l'utilisateur.
  // N'est PAS appelée lors d'un rechargement programmatique (chargerUtilisateur,
  // Copie droits) : ceux-ci n'utilisent jamais selectProfil()/le (change) natif de
  // l'input, donc "Copie droits" garde ses propres menus copiés sans interférence.
  private chargerMenusDuProfil(codeprof: number): void {
    if (!this.nomUtil) return;
    this.svc.getMenusProfil(codeprof).subscribe((r: any) => {
      this.menuRows = (r?.data ?? []).map((m: any) => ({
        checked:  false,
        codeBran: m.codeBran, libeBran: m.libeBran ?? '',
        codeMenu: m.codeMenu ?? '', libeMenu: m.libeMenu ?? '',
        codeModu: m.codeModu ?? '', libeModu: m.libeModu ?? '',
        codeOpti: m.codeOpti ?? '', libeOpti: m.libeOpti ?? '',
        codSouOp: m.codSouOp ?? '', libeSouOp: m.libeSouOp ?? ''
      }));
      // Basculer directement sur l'onglet (sans passer par switchTab(), qui rappelle
      // chargerMenus() depuis le serveur et écraserait aussitôt ce qu'on vient de charger
      // depuis le profil) — l'utilisateur voit immédiatement le résultat.
      this.activeTab = 'menus';
      this.notify('Menus du profil chargés (' + this.menuRows.length + ' lignes) — cliquez Enregistrer pour confirmer', 'info');
    });
  }

  get utilisateursFiltres(): any[] {
    if (!this.copieDroitsSearch.trim()) return this.tousUtilisateurs;
    const s = this.copieDroitsSearch.trim().toUpperCase();
    return this.tousUtilisateurs.filter((u: any) => (u.nomUtil || '').toUpperCase().includes(s));
  }

  get connectesFiltres(): any[] {
    if (!this.connectesSearch.trim()) return this.connectes;
    const s = this.connectesSearch.trim().toUpperCase();
    return this.connectes.filter((u: any) =>
      (u['USERNAME'] || '').toUpperCase().includes(s) ||
      (u['ACCOUNT_STATUS'] || '').toUpperCase().includes(s)
    );
  }

  get isBloque(): boolean {
    if (!this.connecteSelectionne) return false;
    const st: string = this.connecteSelectionne['ACCOUNT_STATUS'] ?? '';
    return st.includes('LOCKED') || st.includes('EXPIRED');
  }

  voirConnectes(): void {
    this.connectesSearch = '';
    this.connecteSelectionne = null;
    this.svc.getConnectes().subscribe((r: any) => {
      this.connectes = r?.data ?? [];
      this.showModalConnectes = true;
    });
  }

  selectionnerConnecte(u: any): void { this.connecteSelectionne = u; }

  ouvrirModificationConnecte(u: any): void {
    this.showModalConnectes = false;
    this.nomUtil = u['USERNAME'];
    this.oracleStatus = u['ACCOUNT_STATUS'] ?? null;
    this.chargerUtilisateur();
    this.ouvrirModalDebloquer();
  }

  // ── Modale Déblocage / réinitialisation compte Oracle existant ──────
  ouvrirModalDebloquer(): void {
    if (!this.nomUtil) return;
    this.debloquer = { newPassword: '', confirmPassword: '' };
    this.debloquerError = '';
    this.showModalDebloquer = true;
  }

  closeModalDebloquer(): void { this.showModalDebloquer = false; }

  confirmerDeblocage(): void {
    const expired = !!this.oracleStatus && this.oracleStatus.includes('EXPIRED');
    if (expired && !this.debloquer.newPassword) {
      this.debloquerError = 'Le compte est EXPIRED : un nouveau mot de passe est obligatoire';
      return;
    }
    if (this.debloquer.newPassword && this.debloquer.newPassword !== this.debloquer.confirmPassword) {
      this.debloquerError = 'Les mots de passe ne correspondent pas';
      return;
    }
    this.debloquerLoading = true;
    this.debloquerError = '';
    this.svc.unlockOracleUser({
      username: this.nomUtil,
      newPassword: this.debloquer.newPassword ? this.debloquer.newPassword.toUpperCase() : null
    }).subscribe({
      next: (r: any) => {
        this.debloquerLoading = false;
        if (r?.success) {
          this.showModalDebloquer = false;
          this.notify('Compte débloqué : ' + this.nomUtil + ' — statut ' + (r?.data?.status ?? 'OPEN'), 'success');
          this.chargerUtilisateur();
        } else {
          this.debloquerError = r?.message ?? 'Erreur inconnue';
        }
      },
      error: (e: any) => {
        this.debloquerLoading = false;
        this.debloquerError = e?.error?.message ?? 'Erreur lors du déblocage';
      }
    });
  }

  // ── Autocomplete ────────────────────────────────────────────────────
  ouvrirDropdown(event: Event, field: string, rowIdx: number): void {
    const input = event.target as HTMLInputElement;
    const rect = input.getBoundingClientRect();
    const val = (input.value ?? '').toString().toUpperCase();

    if (field === 'codeInte' || field === 'posteCodeInte') {
      // Recherche dynamique côté serveur
      this.svc.getIntermediaires(val).subscribe((r: any) => {
        const items = (r?.data ?? []);
        if (!items.length) return;
        this.acDropdown = { visible: true, items, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
      });
      return;
    }

    if (field === 'posteCodpropr') {
      const items = this.profils.filter((p: any) =>
        !val || p.code?.toString().startsWith(val) || (p.libe || '').toUpperCase().includes(val)
      ).slice(0, 20);
      if (!items.length) return;
      this.acDropdown = { visible: true, items, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
      return;
    }

    let items: any[] = [];
    if (field === 'codeBran') {
      items = this.branches.filter((b: any) =>
        !val || b.code?.toString().startsWith(val) || (b.libe || '').toUpperCase().includes(val)
      ).slice(0, 20);
    } else if (field === 'codecate') {
      const codeBran = rowIdx >= 0 ? this.detailRows[rowIdx]?.codeBran : null;
      items = this.categories.filter((c: any) =>
        (!val || c.code?.toString().startsWith(val) || (c.libe || '').toUpperCase().includes(val))
      ).slice(0, 20);
      if (codeBran) {
        // Recharger les catégories filtrées par branche
        this.svc.getCategories(codeBran).subscribe((r: any) => {
          const filtered = (r?.data ?? []).filter((c: any) =>
            !val || c.code?.toString().startsWith(val) || (c.libe || '').toUpperCase().includes(val)
          ).slice(0, 20);
          if (!filtered.length) return;
          this.acDropdown = { visible: true, items: filtered, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
        });
        return;
      }
    } else if (field === 'codeMenu') {
      const menus = Array.from(new Map(this.menuRows.map(m => [m.codeMenu, { code: m.codeMenu, libe: m.libeMenu }])).values());
      items = menus.filter(m => !val || m.code?.toString().startsWith(val) || m.libe?.toUpperCase().includes(val)).slice(0, 20);
    } else if (field === 'menuCodeBran') {
      items = this.branches.filter((b: any) =>
        !val || b.code?.toString().startsWith(val) || (b.libe || '').toUpperCase().includes(val)
      ).slice(0, 20);
    } else if (field === 'menuCodeModu') {
      const codeMenu = rowIdx >= 0 ? this.menuRows[rowIdx]?.codeMenu : null;
      if (!codeMenu) return;
      this.svc.getModulesMenu(codeMenu).subscribe((r: any) => {
        const filtered = (r?.data ?? []).filter((m: any) =>
          !val || m.code?.toString().startsWith(val) || (m.libe || '').toUpperCase().includes(val)
        ).slice(0, 20);
        if (!filtered.length) return;
        this.acDropdown = { visible: true, items: filtered, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
      });
      return;
    } else if (field === 'menuCodeOpti' || field === 'menuCodSouOp') {
      const codeMenu = rowIdx >= 0 ? this.menuRows[rowIdx]?.codeMenu : null;
      const codeModu = rowIdx >= 0 ? this.menuRows[rowIdx]?.codeModu : null;
      if (!codeMenu || !codeModu) return;
      this.svc.getOptionsMenu(codeMenu, codeModu).subscribe((r: any) => {
        const filtered = (r?.data ?? []).filter((o: any) =>
          !val || o.code?.toString().startsWith(val) || (o.libe || '').toUpperCase().includes(val)
        ).slice(0, 20);
        if (!filtered.length) return;
        this.acDropdown = { visible: true, items: filtered, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
      });
      return;
    }
    if (!items.length) return;
    this.acDropdown = { visible: true, items, top: rect.bottom + window.scrollY, left: rect.left + window.scrollX, width: Math.max(rect.width, 260), field, rowIdx };
  }

  choisirDropdown(item: any): void {
    const { field, rowIdx } = this.acDropdown;
    if (field === 'codeInte' && rowIdx >= 0) {
      this.detailRows[rowIdx].codeInte = item.code;
      this.detailRows[rowIdx].libeInte = item.libe ?? '';
    } else if (field === 'codeBran' && rowIdx >= 0) {
      this.detailRows[rowIdx].codeBran = item.code;
      this.detailRows[rowIdx].libeBran = item.libe ?? '';
    } else if (field === 'codecate' && rowIdx >= 0) {
      this.detailRows[rowIdx].codecate = item.code;
      this.detailRows[rowIdx].libeCate = item.libe ?? '';
    } else if (field === 'codeMenu' && rowIdx >= 0) {
      this.menuRows[rowIdx].codeMenu = item.code;
      this.menuRows[rowIdx].libeMenu = item.libe ?? '';
    } else if (field === 'menuCodeBran' && rowIdx >= 0) {
      this.menuRows[rowIdx].codeBran = item.code;
      this.menuRows[rowIdx].libeBran = item.libe ?? '';
    } else if (field === 'menuCodeModu' && rowIdx >= 0) {
      this.menuRows[rowIdx].codeModu = item.code;
      this.menuRows[rowIdx].libeModu = item.libe ?? '';
    } else if (field === 'menuCodeOpti' && rowIdx >= 0) {
      this.menuRows[rowIdx].codeOpti = item.code;
      this.menuRows[rowIdx].libeOpti = item.libe ?? '';
    } else if (field === 'menuCodSouOp' && rowIdx >= 0) {
      this.menuRows[rowIdx].codSouOp = item.code;
      this.menuRows[rowIdx].libeSouOp = item.libe ?? '';
    } else if (field === 'posteCodeInte') {
      this.poste.codeinte = item.code;
      this.poste.libeInte = item.libe ?? '';
    } else if (field === 'posteCodpropr') {
      this.poste.codpropr = item.code;
      this.poste.libeProf = item.libe ?? '';
      this.chargerMenusDuProfil(item.code);
    }
    this.fermerDropdown();
  }

  fermerDropdown(): void { this.acDropdown.visible = false; }

  copieProduits(): void { this.notify('Sélectionnez d\'abord l\'utilisateur source via Copie droits', 'warning'); }

  openModalCreation(): void {
    this.creation = {
      username: this.nomUtil || '', password: '', confirmPassword: '',
      tablespace: '', tempTablespace: '', profil: 'DEFAULT',
      possibiliteCreation: false, utilisateurTransfert: false,
      debloquer: false, bloquer: false
    };
    this.creationError = '';
    this.showModalCreation = true;
  }

  closeModalCreation(): void { this.showModalCreation = false; }

  confirmerCreation(): void {
    if (!this.creation.username) { this.creationError = 'Nom utilisateur obligatoire'; return; }
    if (!this.creation.password) { this.creationError = 'Mot de passe obligatoire'; return; }
    if (this.creation.password !== this.creation.confirmPassword) {
      this.creationError = 'Les mots de passe ne correspondent pas'; return;
    }
    this.creationLoading = true; this.creationError = '';
    this.svc.createOracleUser({
      username:            this.creation.username.toUpperCase(),
      password:            this.creation.password.toUpperCase(),
      tablespace:          this.creation.tablespace    || 'USERS',
      tempTablespace:      this.creation.tempTablespace || 'TEMP',
      profil:              this.creation.profil         || 'DEFAULT',
      possibiliteCreation: this.creation.possibiliteCreation
    }).subscribe({
      next: (r: any) => {
        this.creationLoading = false;
        if (r?.data) {
          this.showModalCreation = false;
          const newNom = this.creation.username.toUpperCase();
          this.nomUtil  = newNom;
          this.isNewUser = true;
          this.etatUtilisateur = 'NOUVEAU';
          this.oracleStatus = 'OPEN';
          this.poste    = { nomUtil: newNom };
          this.detailRows = [];
          this.menuRows   = [];
          this.syncFlagsFromPoste();
          this.activeTab = 'autorisations';
          this.notify('Utilisateur Oracle créé : ' + newNom + ' — complétez et enregistrez', 'success');
        } else {
          this.creationError = r?.message ?? 'Erreur inconnue';
        }
      },
      error: (e: any) => {
        this.creationLoading = false;
        this.creationError = e?.error?.message ?? 'Erreur lors de la création Oracle';
      }
    });
  }


  confirmerCopieDroits(): void {
    if (!this.copieDroitsSource || !this.nomUtil) return;
    if (this.isNewUser && this.poste.codeinte == null) {
      this.notify('Renseignez d\'abord le champ Intermédiaire pour ' + this.nomUtil + ' avant de copier des droits', 'warning');
      return;
    }
    this.copieDroitsLoading = true;
    this.svc.copieDroits(this.copieDroitsSource, this.nomUtil, this.poste.codeinte).subscribe({
      next: (r: any) => {
        this.copieDroitsLoading = false;
        if (r?.success === false) {
          this.notify('Erreur : ' + (r?.message ?? 'Copie échouée'), 'danger');
          return;
        }
        this.showModalCopieDroits = false;
        this.notify('Droits copiés depuis ' + this.copieDroitsSource + ' vers ' + this.nomUtil, 'success');
        this.chargerUtilisateur();
      },
      error: (err: any) => {
        this.copieDroitsLoading = false;
        const msg = err?.error?.message ?? err?.error?.error ?? 'Erreur lors de la copie des droits';
        this.notify(msg, 'danger');
      }
    });
  }

  openModalCopieDroits(): void {
    if (!this.nomUtil) { this.notify('Veuillez d\'abord saisir un nom d\'utilisateur', 'warning'); return; }
    if (this.isNewUser && this.poste.codeinte == null) {
      this.notify('Renseignez d\'abord le champ Intermédiaire pour ' + this.nomUtil + ' avant de copier des droits', 'warning');
      return;
    }
    this.copieDroitsSource = '';
    this.copieDroitsSearch = '';
    this.showModalCopieDroits = true;
  }

  private syncFlagsFromPoste(): void {
    this.flagCtrimpat = this.poste.ctrimpat === 'O';
    this.flagFlagfoia = this.poste.flagfoia === 'O';
    this.flagAucrasva = this.poste.aucrasva === 'O';
    this.flagAczoatpr = this.poste.aczoatpr === 'O';
    this.flagFordevat = this.poste.fordevat === 'O';
    this.flagOusisusi = this.poste.ousisusi === 'O';
    this.flagSuivsini = this.poste.suivsini === 'O';
    this.flagValtecre = this.poste.valtecre === 'O';
    this.flagValcomre = this.poste.valcomre === 'O';
    this.flagForintre = this.poste.forintre === 'O';
    this.flagAutaccbe = this.poste.autaccbe === 'O';
    this.flagForinteq = this.poste.forinteq === 'O';
    this.flagAutocomp = (this.poste.autocomp ?? 0) === 1;
    this.flagDevarapp = this.poste.devarapp === 'O';
    this.flagRecutech = this.poste.recutech === 'O';
  }

  private syncFlagsToPoste(): void {
    this.poste.ctrimpat = this.flagCtrimpat ? 'O' : 'N';
    this.poste.flagfoia = this.flagFlagfoia ? 'O' : 'N';
    this.poste.aucrasva = this.flagAucrasva ? 'O' : 'N';
    this.poste.aczoatpr = this.flagAczoatpr ? 'O' : 'N';
    this.poste.fordevat = this.flagFordevat ? 'O' : 'N';
    this.poste.ousisusi = this.flagOusisusi ? 'O' : 'N';
    this.poste.suivsini = this.flagSuivsini ? 'O' : 'N';
    this.poste.valtecre = this.flagValtecre ? 'O' : 'N';
    this.poste.valcomre = this.flagValcomre ? 'O' : 'N';
    this.poste.forintre = this.flagForintre ? 'O' : 'N';
    this.poste.autaccbe = this.flagAutaccbe ? 'O' : 'N';
    this.poste.forinteq = this.flagForinteq ? 'O' : 'N';
    this.poste.autocomp = this.flagAutocomp ? 1 : 0;
    this.poste.devarapp = this.flagDevarapp ? 'O' : 'N';
    this.poste.recutech = this.flagRecutech ? 'O' : 'N';
  }

  private notify(msg: string, type: string): void {
    this.toast = { show: true, msg, type };
    setTimeout(() => this.toast.show = false, 4000);
  }
}
