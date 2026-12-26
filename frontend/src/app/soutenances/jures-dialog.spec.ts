import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { JuresDialog } from './jures-dialog';
import { JuresFiliere, JureVue } from './jures.api';

registerLocaleData(localeFr);

const jure = (id: number, nom: string, autres: Partial<JureVue> = {}): JureVue => ({
  id,
  nom,
  departement: 'Génie informatique',
  duDepartement: true,
  encadreUnProjet: false,
  actif: true,
  autorise: true,
  ...autres,
});

const proposition: JuresFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  departement: 'Génie informatique',
  enregistree: false,
  dateModification: null,
  auteur: null,
  encadrantExterne: false,
  minimum: 2,
  jures: [
    jure(1, 'Hawa Ahmat'),
    jure(2, 'Ali Mahamat'),
    jure(3, 'Moussa Abakar', {
      departement: 'Langues',
      duDepartement: false,
      autorise: false,
      encadreUnProjet: true,
    }),
    jure(4, 'Fatimé Djibrine', { departement: null, duDepartement: false, autorise: false }),
  ],
};

describe('JuresDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  async function creer(liste: JuresFiliere) {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [JuresDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: { filiereId: 2, code: 'RT' } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(JuresDialog);
    fixture.detectChanges();
    http.expectOne('/api/plannings/filieres/2/jures').flush(liste);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const texte = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  const cases = (el: HTMLElement) => [
    ...el.querySelectorAll<HTMLInputElement>('input[type=checkbox]'),
  ];
  const enregistrer = (el: HTMLElement) =>
    [...el.querySelectorAll<HTMLButtonElement>('button')].find((b) =>
      b.textContent!.includes('Enregistrer la liste'),
    )!;

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('présente la proposition par département, la filière d’abord', async () => {
    const { el } = await creer(proposition);
    expect(texte(el.querySelector('.etat'))).toContain(
      'Proposition : les enseignants du département Génie informatique sont cochés.',
    );
    expect([...el.querySelectorAll('legend')].map(texte)).toEqual([
      'Département de la filière : Génie informatique',
      'Langues',
      'Sans département',
    ]);
    expect(cases(el).map((c) => c.checked)).toEqual([true, true, false, false]);
    expect(texte(el.querySelector('fieldset:nth-of-type(2)'))).toContain(
      'Moussa Abakar · encadre un projet de la filière',
    );
    expect(texte(el.querySelector('.bilan[role=status]'))).toContain('2 jurés actifs cochés.');
  });

  it('rappelle la date et l’auteur d’une liste enregistrée', async () => {
    const { el } = await creer({
      ...proposition,
      enregistree: true,
      dateModification: '2026-12-26T14:30:00Z',
      auteur: 'Brahim Oumar',
    });
    expect(texte(el.querySelector('.etat'))).toMatch(
      /Liste enregistrée le 26 décembre 2026 à \d\d:30 par Brahim Oumar\./,
    );
  });

  it('filtre par nom sans tenir compte des accents, en gardant les cases cochées', async () => {
    const { fixture, el } = await creer(proposition);
    const recherche = el.querySelector<HTMLInputElement>('input[type=search]')!;
    recherche.value = 'fatime';
    recherche.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(cases(el)).toHaveLength(1);
    expect(texte(el.querySelector('mat-checkbox'))).toBe('Fatimé Djibrine');

    recherche.value = 'zzz';
    recherche.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(el.textContent).toContain('Aucun enseignant ne correspond à « zzz ».');

    recherche.value = '';
    recherche.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(cases(el).map((c) => c.checked)).toEqual([true, true, false, false]);
  });

  it('bloque l’enregistrement sous le minimum de jurés actifs, en toutes lettres', async () => {
    const { fixture, el } = await creer(proposition);
    cases(el)[1].click();
    fixture.detectChanges();

    const bilan = el.querySelector('.bilan[role=status]')!;
    expect(bilan.querySelector('mat-icon')!.textContent).toBe('warning');
    expect(texte(bilan)).toContain(
      'Cochez au moins 2 jurés actifs : un président et un rapporteur.',
    );
    expect(enregistrer(el).disabled).toBe(true);
  });

  it('ne compte pas un juré inactif et le signale', async () => {
    const { el } = await creer({
      ...proposition,
      enregistree: true,
      dateModification: '2026-12-26T14:30:00Z',
      auteur: 'Brahim Oumar',
      jures: [jure(1, 'Hawa Ahmat'), jure(2, 'Ali Mahamat', { actif: false })],
    });
    expect(texte(el.querySelector('mat-checkbox:nth-of-type(2)'))).toBe(
      'Ali Mahamat · inactif : ignoré à la génération',
    );
    expect(texte(el.querySelector('.bilan[role=status]'))).toContain('Cochez au moins 2 jurés');
    expect(enregistrer(el).disabled).toBe(true);
  });

  it('avertit sans bloquer quand un encadrant externe demande 3 jurés', async () => {
    const { fixture, el } = await creer({ ...proposition, encadrantExterne: true });
    expect(texte(el.querySelector('.avertissement'))).toContain(
      'Un projet de RT a un encadrant externe',
    );
    expect(enregistrer(el).disabled).toBe(false);

    cases(el)[2].click();
    fixture.detectChanges();
    expect(el.querySelector('.avertissement')).toBeNull();
  });

  it('enregistre les jurés cochés et ferme le dialogue avec la liste', async () => {
    const { fixture, el } = await creer(proposition);
    cases(el)[2].click();
    fixture.detectChanges();
    enregistrer(el).click();

    const req = http.expectOne({ method: 'PUT', url: '/api/plannings/filieres/2/jures' });
    expect([...req.request.body.jures].sort()).toEqual([1, 2, 3]);
    const enregistree = { ...proposition, enregistree: true };
    req.flush(enregistree);
    expect(fermer).toHaveBeenCalledWith(enregistree);
  });

  it('affiche le refus du serveur sans fermer', async () => {
    const { fixture, el } = await creer(proposition);
    enregistrer(el).click();
    http.expectOne('/api/plannings/filieres/2/jures').flush(
      {
        detail:
          "La liste des jurés de RT vient d'être enregistrée par quelqu'un d'autre : " +
          'rechargez la page pour voir son état actuel.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toContain("vient d'être enregistrée");
    expect(fermer).not.toHaveBeenCalled();
    expect(enregistrer(el).disabled).toBe(false);
  });

  it('affiche l’erreur de lecture et ne propose pas d’enregistrer', () => {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [JuresDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: { filiereId: 9, code: 'XX' } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(JuresDialog);
    fixture.detectChanges();
    http
      .expectOne('/api/plannings/filieres/9/jures')
      .flush({ detail: 'Filière introuvable.' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(texte(el.querySelector('[role=alert]'))).toBe('Filière introuvable.');
    expect(el.querySelector('app-chargement')).toBeNull();
    expect(enregistrer(el).disabled).toBe(true);
  });
});
