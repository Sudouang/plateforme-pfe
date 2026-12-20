import { nomLu, normaliser, texteAffiche } from './nom-lu';

function element(html: string): HTMLElement {
  const e = document.createElement('a');
  e.innerHTML = html;
  return e;
}

describe('nomLu et texteAffiche', () => {
  const e = element(`<span aria-hidden="true">AB</span><strong>Awa</strong><span>Brahim</span>
    <span class="cdk-visually-hidden">, menu du compte</span>`);

  it('lisent le texte, séparé par des espaces, sans les parties aria-hidden', () => {
    expect(nomLu(e)).toBe('Awa Brahim menu du compte');
  });

  it("n'affichent pas le texte réservé aux lecteurs d'écran", () => {
    expect(texteAffiche(e)).toBe('Awa Brahim');
  });

  it('comparent sans ponctuation ni espaces superflus', () => {
    expect(normaliser('  INSTA Abéché – Gestion,  des PFE. ')).toBe('INSTA Abéché Gestion des PFE');
  });
});
