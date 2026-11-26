import { ProfilType } from '../../shared/enum/ProfilType';

/** Routes de login par portail */
export const PORTAL_LOGIN_ROUTES: Record<ProfilType, string> = {
  [ProfilType.PAYLOAD]: '/login-payload',
  [ProfilType.ESPHERE]: '/login',
};

/**
 * Détermine le portail actif à partir d'une URL.
 * Règle : toute URL contenant "payload", "/certificates" ou "/stock" → PAYLOAD, sinon ESPHERE.
 */
export function detectPortalFromUrl(url: string): ProfilType {
  return hasExplicitPortalSignal(url) ?? ProfilType.ESPHERE;
}

/**
 * Comme detectPortalFromUrl, mais retourne null quand l'URL ne porte aucun indice de portail
 * (ex: racine '/', ou toute route générique du layout). Permet aux appelants de distinguer
 * "l'URL désigne explicitement un portail" de "on est en train de deviner par défaut".
 */
export function hasExplicitPortalSignal(url: string): ProfilType | null {
  const u = url.toLowerCase();
  if (
    u.includes('payload') ||
    u.includes('/certificates') ||
    u.includes('/stock')
  ) {
    return ProfilType.PAYLOAD;
  }
  if (u.includes('/login')) {
    return ProfilType.ESPHERE;
  }
  return null;
}

/** Clé localStorage : dernier portail sur lequel l'utilisateur s'est authentifié avec succès. */
const LAST_PORTAL_KEY = 'esphere_last_active_portal';

/** À appeler à chaque session persistée (login/refresh) pour retenir l'affinité de portail. */
export function setLastActivePortal(portal: ProfilType): void {
  try { localStorage.setItem(LAST_PORTAL_KEY, portal); } catch { /* localStorage indisponible */ }
}

/** Dernier portail connu pour ce navigateur, ou null si jamais authentifié. */
export function getLastActivePortal(): ProfilType | null {
  try {
    const raw = localStorage.getItem(LAST_PORTAL_KEY);
    return raw === ProfilType.PAYLOAD || raw === ProfilType.ESPHERE ? (raw as ProfilType) : null;
  } catch {
    return null;
  }
}

/**
 * Portail à utiliser pour une URL donnée, à utiliser par tous les guards/intercepteurs :
 * signal explicite dans l'URL en priorité, sinon dernier portail authentifié dans ce navigateur,
 * sinon ESPHERE par défaut. Évite qu'une route partagée entre portails (ex: '/admin-agences',
 * '/users') sans mot-clé de portail dans son URL ne retombe à tort sur ESPHERE pour un
 * utilisateur PAYLOAD authentifié.
 */
export function resolveActivePortal(url: string): ProfilType {
  return hasExplicitPortalSignal(url) ?? getLastActivePortal() ?? ProfilType.ESPHERE;
}
