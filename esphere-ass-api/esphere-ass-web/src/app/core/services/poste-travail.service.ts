import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/gateway-proxy/api/esphere-ass-microservice-admin/poste-travail`;

@Injectable({ providedIn: 'root' })
export class PosteTravailService {

  constructor(private http: HttpClient) {}

  findAll(): Observable<any> {
    return this.http.get(`${BASE}`);
  }

  findByNomUtil(nomUtil: string): Observable<any> {
    return this.http.get(`${BASE}/${encodeURIComponent(nomUtil)}`);
  }

  getStatut(nomUtil: string): Observable<any> {
    return this.http.get(`${BASE}/${encodeURIComponent(nomUtil)}/statut`);
  }

  save(dto: any): Observable<any> {
    return this.http.post(`${BASE}`, dto);
  }

  update(nomUtil: string, dto: any): Observable<any> {
    return this.http.put(`${BASE}/${encodeURIComponent(nomUtil)}`, dto);
  }

  delete(nomUtil: string): Observable<any> {
    return this.http.delete(`${BASE}/${encodeURIComponent(nomUtil)}`);
  }

  getDetails(nomUtil: string): Observable<any> {
    return this.http.get(`${BASE}/${encodeURIComponent(nomUtil)}/details`);
  }

  saveDetails(nomUtil: string, rows: any[]): Observable<any> {
    return this.http.post(`${BASE}/${encodeURIComponent(nomUtil)}/details/batch`, rows);
  }

  getMenus(nomUtil: string): Observable<any> {
    return this.http.get(`${BASE}/${encodeURIComponent(nomUtil)}/menus`);
  }

  saveMenus(nomUtil: string, rows: any[]): Observable<any> {
    return this.http.post(`${BASE}/${encodeURIComponent(nomUtil)}/menus/batch`, rows);
  }

  getProfils(): Observable<any> {
    return this.http.get(`${BASE}/referentiels/profils`);
  }

  getBranches(): Observable<any> {
    return this.http.get(`${BASE}/referentiels/branches`);
  }

  getIntermediaires(search: string = ''): Observable<any> {
    return this.http.get(`${BASE}/referentiels/intermediaires`, { params: { search } });
  }

  getCategories(codebran?: number): Observable<any> {
    const params: any = codebran != null ? { codebran } : {};
    return this.http.get(`${BASE}/referentiels/categories`, { params });
  }

  getTablespaces(): Observable<any> {
    return this.http.get(`${BASE}/referentiels/tablespaces`);
  }

  getOracleProfils(): Observable<any> {
    return this.http.get(`${BASE}/referentiels/oracle-profils`);
  }

  getModulesMenu(codemenu: string): Observable<any> {
    return this.http.get(`${BASE}/referentiels/modules-menu`, { params: { codemenu } });
  }

  getOptionsMenu(codemenu: string, codemodu: string): Observable<any> {
    return this.http.get(`${BASE}/referentiels/options-menu`, { params: { codemenu, codemodu } });
  }

  getMenusProfil(codeprof: number): Observable<any> {
    return this.http.get(`${BASE}/referentiels/menus-profil/${codeprof}`);
  }

  getConnectes(): Observable<any> {
    return this.http.get(`${BASE}/connectes`);
  }

  createOracleUser(req: any): Observable<any> {
    return this.http.post(`${BASE}/oracle-user`, req);
  }

  unlockOracleUser(req: any): Observable<any> {
    return this.http.post(`${BASE}/oracle-user/unlock`, req);
  }

  copieDroits(source: string, cible: string, codeinte?: number | null): Observable<any> {
    return this.http.post(`${BASE}/copie-droits`, { source, cible, codeinte });
  }
}
