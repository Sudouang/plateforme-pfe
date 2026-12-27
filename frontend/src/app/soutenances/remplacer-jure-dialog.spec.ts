import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ChoixJury } from './planning.api';
import { DonneesRemplacerJureDialog, RemplacerJureDialog } from './remplacer-jure-dialog';

registerLocaleData(localeFr);

const data: DonneesRemplacerJureDialog = {
  planningId: 50,
  code: 'RT',
  role: 'PRESIDENT',
  soutenance: {
    id: 7,
    date: '2027-06-14',
    heureDebut: '08:00:00',
    heureFin: '08:45:00',
    salle: 'Salle A',
    statut: 'BROUILLON',
    projet: {
      sujet: 'Portail client',
      etudiants: [],
      encadrant: 'Hawa Ahmat',
      encadrantExterne: false,
    },
    jury: [],
    creneauId: 101,
    salleId: 11,
    deplacee: false,
    juryModifie: false,
    placeeALaMain: false,
  },
};

const choix: ChoixJury = {
  version: 3,
  soutenanceId: 7,
  role: 'PRESIDENT',
  actuel: 'Ali Mahamat',
  jures: [
    {
      utilisateurId: 1,
      nom: 'Ali Mahamat',
      jurys: 2,
      actuel: true,
      possible: false,
      echange: null,
      raison: null,
    },
    {
      utilisateurId: 2,
      nom: 'Moussa Abakar',
      jurys: 1,
      actuel: false,
      possible: true,
      echange: 'RAPPORTEUR',
      raison: null,
    },
    {
      utilisateurId: 3,
      nom: 'Zara Issa',
      jurys: 0,
      actuel: false,
      possible: true,
      echange: null,
      raison: null,
    },
    {
      utilisateurId: 4,
      nom: 'Fatime Oumar',
      jurys: 0,
      actuel: false,
      possible: false,
      echange: null,
      raison: "Fatime Oumar n'est pas disponible à cette heure.",
    },
    {
      utilisateurId: 5,
      nom: 'Hawa Ahmat',
      jurys: 3,
      actuel: false,
      possible: false,
      echange: null,
      raison:
        'Hawa Ahmat encadre ce projet et siège d’office comme encadrant : son rôle ne change pas.',
    },
  ],
};

describe('RemplacerJureDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer(donnees: DonneesRemplacerJureDialog = data) {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [RemplacerJureDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MAT_DIALOG_DATA, useValue: donnees },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RemplacerJureDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function rafraichir(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }) {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();

  afterEach(() => http.verify());

  it('montre le membre actuel, l’échange et les possibles, puis sur demande les refusés', async () => {
    const { fixture, el } = creer();
    http.expectOne('/api/plannings/50/soutenances/7/jury/PRESIDENT/choix').flush(choix);
    await rafraichir(fixture);

    expect(texte(el.querySelector('h2')!)).toBe('Remplacer le président – RT');
    expect(el.textContent).toContain('Président actuel : Ali Mahamat.');
    expect(texte(el.querySelector('[role=status]')!)).toContain(
      '2 personnes possibles pour ce rôle. Le nombre de jurys compte seulement ceux de ce planning.',
    );
    const lignes = [...el.querySelectorAll('mat-radio-button')].map(texte);
    expect(lignes).toEqual([
      'Ali Mahamat (président actuel) · 2 jurys dans ce planning',
      'Moussa Abakar (rapporteur de ce jury) · 1 jury dans ce planning',
      'Zara Issa · aucun jury dans ce planning',
    ]);
    // Un membre du jury n'est pas « refusé » : il échange son rôle.
    expect(texte(el.querySelector('.echange')!)).toBe(
      'group Échangera son rôle avec Ali Mahamat, qui deviendra rapporteur.',
    );
    expect(el.querySelector('.raison')).toBeNull();

    el.querySelector<HTMLInputElement>('mat-checkbox input')!.click();
    await rafraichir(fixture);
    expect(el.querySelectorAll('mat-radio-button')).toHaveLength(5);
    expect([...el.querySelectorAll('.raison span')].map(texte)).toEqual([
      "Refusé : Fatime Oumar n'est pas disponible à cette heure.",
      'Refusé : Hawa Ahmat encadre ce projet et siège d’office comme encadrant : son rôle ne change pas.',
    ]);
    expect(el.querySelector('.raison mat-icon')!.textContent).toBe('block');
  });

  it('signale ce qu’un échange possible ne corrige pas', async () => {
    const { fixture, el } = creer();
    const remarque =
      "Moussa Abakar n'est plus dans les jurés autorisés de RT. L'échange ne corrige pas ce point.";
    http.expectOne({ method: 'GET' }).flush({
      ...choix,
      jures: [choix.jures[0], { ...choix.jures[1], raison: remarque }],
    });
    await rafraichir(fixture);

    expect(texte(el.querySelector('.echange')!)).toContain(remarque);
    expect(el.querySelector('.raison')).toBeNull();
  });

  it('rend la personne choisie, et rien tant qu’aucune n’est choisie', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush(choix);
    await rafraichir(fixture);
    const valider = el.querySelector<HTMLButtonElement>('button[type=submit]')!;
    expect(valider.disabled).toBe(true);
    fixture.componentInstance['valider']();
    expect(fermer).not.toHaveBeenCalled();

    el.querySelectorAll<HTMLInputElement>('mat-radio-button input')[2].click();
    await rafraichir(fixture);
    expect(valider.disabled).toBe(false);
    valider.click();
    expect(fermer).toHaveBeenCalledWith(choix.jures[2]);
  });

  it('dit quand personne d’autre ne convient', async () => {
    const { fixture, el } = creer();
    http.expectOne({ method: 'GET' }).flush({ ...choix, jures: [choix.jures[0], choix.jures[3]] });
    await rafraichir(fixture);
    expect(el.querySelector('[role=status]')!.textContent).toContain(
      'Aucune autre personne possible pour ce rôle.',
    );
  });

  it('accorde le titre et le groupe de choix pour l’examinateur', async () => {
    const { fixture, el } = creer({ ...data, role: 'EXAMINATEUR' });
    http
      .expectOne('/api/plannings/50/soutenances/7/jury/EXAMINATEUR/choix')
      .flush({ ...choix, role: 'EXAMINATEUR' });
    await rafraichir(fixture);
    expect(texte(el.querySelector('h2')!)).toBe("Remplacer l'examinateur – RT");
    expect(el.querySelector('mat-radio-group')!.getAttribute('aria-label')).toBe(
      'Nouvel examinateur',
    );
  });

  it('affiche l’erreur du serveur', async () => {
    const { fixture, el } = creer();
    http
      .expectOne({ method: 'GET' })
      .flush(
        { detail: 'Ce jury n’a pas d’examinateur : l’encadrant du projet est de l’INSTA.' },
        { status: 409, statusText: 'Conflict' },
      );
    await rafraichir(fixture);
    expect(el.querySelector('[role=alert]')!.textContent).toContain('n’a pas d’examinateur');
  });
});
