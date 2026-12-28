import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ApercuRetrait } from './planning.api';
import { DonneesRetirerDialog, RetirerDialog } from './retirer-dialog';

registerLocaleData(localeFr);

const data: DonneesRetirerDialog = { planningId: 50, code: 'RT' };
const MOTIF = 'Président du jury malade le jour prévu';

function apercu(partiel: Partial<ApercuRetrait>): ApercuRetrait {
  return {
    version: 6,
    refus: null,
    aPrevenir: 9,
    nonPrevenus: [],
    convocationsEnvoyees: true,
    premiereSoutenance: '2027-06-14T07:00:00Z',
    ...partiel,
  };
}

describe('RetirerDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  async function creer(reponse: ApercuRetrait) {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [RetirerDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RetirerDialog);
    fixture.detectChanges();
    http.expectOne('/api/plannings/50/retrait').flush(reponse);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();
  const boutons = (el: HTMLElement) =>
    [...el.querySelectorAll<HTMLButtonElement>('mat-dialog-actions button')].map(texte);

  function saisir(fixture: { detectChanges(): void }, el: HTMLElement, valeur: string) {
    const zone = el.querySelector('textarea')!;
    zone.value = valeur;
    zone.dispatchEvent(new Event('input'));
    zone.dispatchEvent(new Event('blur'));
    fixture.detectChanges();
  }

  async function soumettre(
    fixture: { detectChanges(): void; whenStable(): Promise<unknown> },
    el: HTMLElement,
  ) {
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    // Le champ passe en erreur, puis le champ de formulaire affiche le message à la place de l'aide.
    await fixture.whenStable();
    TestBed.tick();
  }

  afterEach(() => http.verify());

  it('dit combien de personnes seront prévenues, qui ne le sera pas, et jusqu’à quand', async () => {
    const { el } = await creer(apercu({ nonPrevenus: ['Ali Mahamat'] }));
    expect(texte(el)).toContain(
      'Le planning revient au brouillon : ses soutenances, ses jurys et ses ajustements sont gardés.',
    );
    expect(texte(el)).toContain(
      'Règle provisoire, à confirmer par l’établissement.'.replace('’', "'"),
    );
    expect(texte(el)).toContain(
      'Le retrait reste possible jusqu’au début de la première soutenance, le lundi 14 juin 2027 à 08:00 (heure de N’Djamena).'.replace(
        /’/g,
        "'",
      ),
    );
    expect(texte(el.querySelector('.prevenus')!)).toBe(
      'notifications_active9 personnes convoquées recevront automatiquement un e-mail et une ' +
        'notification : leur convocation n’est plus valable ; si elles sont toujours concernées ' +
        'après la correction, elles en recevront une nouvelle.',
    );
    expect(el.querySelector('.prevenus')!.getAttribute('role')).toBe('status');
    expect(texte(el)).toContain(
      'Compte désactivé depuis la convocation, non prévenu : Ali Mahamat.',
    );
    expect(texte(el.querySelector('#aide-motif')!)).toBe(
      'Le motif est obligatoire, de 10 à 500 caractères. Il est lu seulement par le responsable de ' +
        "la filière et l'administration, et ne figure dans aucun e-mail ni aucune notification.",
    );
    expect(el.querySelector('textarea')!.getAttribute('aria-describedby')).toContain('aide-motif');
    expect(boutons(el)).toEqual(['Annuler', 'edit Retirer la publication']);
    expect(el.querySelector('mat-dialog-actions button.annuler')).not.toBeNull();
  });

  it('dit aussi quand personne ne sera prévenu', async () => {
    const { el } = await creer(apercu({ convocationsEnvoyees: false, aPrevenir: 0 }));
    expect(texte(el.querySelector('.prevenus')!)).toBe(
      'infoLes convocations de cette publication n’ont pas été envoyées : personne ne sera prévenu.',
    );
    TestBed.resetTestingModule();
    const autre = await creer(apercu({ aPrevenir: 0, nonPrevenus: ['Ali Mahamat'] }));
    expect(texte(autre.el.querySelector('.prevenus')!)).toBe(
      'infoPersonne ne sera prévenu : aucune personne convoquée n’a encore un compte actif.',
    );
  });

  it('accorde la phrase au singulier', async () => {
    const { el } = await creer(apercu({ aPrevenir: 1 }));
    expect(texte(el.querySelector('.prevenus')!)).toBe(
      'notifications_active1 personne convoquée recevra automatiquement un e-mail et une ' +
        'notification : sa convocation n’est plus valable ; si elle est toujours concernée après ' +
        'la correction, elle en recevra une nouvelle.',
    );
  });

  it('exige un motif d’au moins 10 caractères, puis renvoie la version et le motif nettoyé', async () => {
    const { fixture, el } = await creer(apercu({}));
    await soumettre(fixture, el);
    expect(fermer).not.toHaveBeenCalled();
    expect(texte(el.querySelector('mat-error')!)).toBe(
      'Le motif doit compter au moins 10 caractères.',
    );

    saisir(fixture, el, '  Malade   ');
    await soumettre(fixture, el);
    expect(fermer).not.toHaveBeenCalled();
    expect(el.querySelector('textarea')!.getAttribute('maxlength')).toBe('500');

    saisir(fixture, el, `  ${MOTIF}  `);
    expect(texte(el)).toContain(`${MOTIF.length + 4} / 500`);
    await soumettre(fixture, el);
    expect(fermer).toHaveBeenCalledWith({ version: 6, motif: MOTIF });
  });

  it('donne le refus du serveur et ne propose que de fermer', async () => {
    const refus =
      'La première soutenance de RT a commencé le lundi 14 juin 2027 à 8 h 00 : la publication ne se retire plus.';
    const { fixture, el } = await creer(apercu({ refus }));
    expect(texte(el.querySelector('.bloque')!)).toBe(`blockRetrait impossible. ${refus}`);
    expect(el.querySelector('textarea')).toBeNull();
    expect(boutons(el)).toEqual(['Fermer']);
    await soumettre(fixture, el);
    expect(fermer).not.toHaveBeenCalled();
  });

  it('affiche une erreur de lecture', async () => {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [RetirerDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: data },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RetirerDialog);
    fixture.detectChanges();
    http
      .expectOne('/api/plannings/50/retrait')
      .flush({ detail: 'Filière introuvable.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(texte(el.querySelector('[role="alert"]')!)).toBe('Filière introuvable.');
    expect(boutons(el)).toEqual(['Fermer']);
  });
});
