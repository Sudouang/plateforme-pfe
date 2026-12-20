/**
 * Outils de test du critère WCAG 2.5.3, « Étiquette dans le nom » (US-70) : le nom lu d'une
 * commande doit commencer par le texte qu'elle affiche, pour qu'un utilisateur de la commande
 * vocale puisse l'activer en disant ce qu'il voit.
 *
 * Valables pour un élément nommé par son contenu, sans `aria-label` : ils parcourent ses nœuds de
 * texte et les séparent par des espaces, comme le fait le navigateur entre des blocs.
 */

/** Ce qu'un lecteur d'écran lit : tout le texte, sauf les parties `aria-hidden`. */
export function nomLu(element: Element): string {
  return textes(element, (e) => e.getAttribute('aria-hidden') === 'true');
}

/**
 * Ce que l'écran montre : tout le texte, sauf celui réservé aux lecteurs d'écran
 * (`cdk-visually-hidden`) et les décorations `aria-hidden` (icônes, initiales de l'avatar).
 */
export function texteAffiche(element: Element): string {
  return textes(
    element,
    (e) => e.classList.contains('cdk-visually-hidden') || e.getAttribute('aria-hidden') === 'true',
  );
}

/** Forme comparable : sans ponctuation ni espaces superflus, comme l'audit de Lighthouse (axe). */
export function normaliser(texte: string): string {
  return texte
    .replace(/[.,;:!?–—-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function textes(racine: Element, exclu: (e: Element) => boolean): string {
  const morceaux: string[] = [];
  const parcourir = (noeud: Node): void => {
    if (noeud.nodeType === Node.TEXT_NODE) {
      morceaux.push(noeud.textContent ?? '');
    } else if (noeud instanceof Element && !exclu(noeud)) {
      noeud.childNodes.forEach(parcourir);
    }
  };
  racine.childNodes.forEach(parcourir);
  return normaliser(morceaux.join(' '));
}
