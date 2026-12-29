/** Mémorise, dans le navigateur, le choix « menu réduit ». */
export const CLE_MENU_REDUIT = 'pfe.menu-reduit';

export function lireMenuReduit(): boolean {
  return localStorage.getItem(CLE_MENU_REDUIT) === 'oui';
}

export function enregistrerMenuReduit(reduit: boolean): void {
  localStorage.setItem(CLE_MENU_REDUIT, reduit ? 'oui' : 'non');
}
