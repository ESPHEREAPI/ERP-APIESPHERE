import { Injectable } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

export interface MenuTreeItem {
  codeModu:  string;
  menuAsso:  string | null;
  label:     string;
  formAppl:  string | null;
  ordre:     number;
  children:  MenuTreeItem[];
}

export interface ActiveModule {
  code:  string;
  title: string;
  icon:  string;
  menus?: MenuTreeItem[];
}

const SESSION_KEY = 'esphere_active_module';

@Injectable({ providedIn: 'root' })
export class ActiveModuleService {

  private readonly _module$ = new BehaviorSubject<ActiveModule | null>(
    ActiveModuleService.restore()
  );
  readonly activeModule$ = this._module$.asObservable();

  private static restore(): ActiveModule | null {
    try {
      const raw = sessionStorage.getItem(SESSION_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch { return null; }
  }

  set(module: ActiveModule): void {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(module));
    this._module$.next(module);
  }

  clear(): void {
    sessionStorage.removeItem(SESSION_KEY);
    this._module$.next(null);
  }

  get current(): ActiveModule | null { return this._module$.getValue(); }

  setMenus(menus: MenuTreeItem[]): void {
    const current = this._module$.getValue();
    if (current) {
      const updated = { ...current, menus };
      sessionStorage.setItem(SESSION_KEY, JSON.stringify(updated));
      this._module$.next(updated);
    }
  }
}
