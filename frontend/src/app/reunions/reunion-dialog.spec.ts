import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { aujourdhui, DonneesReunion, ReunionDialog } from './reunion-dialog';
import { ReunionVue } from './reunions.api';

const reunion: ReunionVue = {
  id: 2,
  date: '2026-12-10',
  resume: 'Plan du rapport validé.',
  creePar: 'Hawa Ahmat',
  creeLe: '2026-12-10T15:00:00Z',
  modifieLe: null,
  taches: [
    {
      id: 11,
      libelle: 'Corriger le diagramme',
      echeance: '2026-12-12',
      faite: true,
      faitePar: 'Ali Haggar',
      faiteLe: '2026-12-11T10:00:00Z',
      enRetard: false,
    },
    {
      id: 12,
      libelle: 'Tâche abandonnée',
      echeance: null,
      faite: false,
      faitePar: null,
      faiteLe: null,
      enRetard: false,
    },
  ],
};

describe('ReunionDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer(existante?: ReunionVue) {
    fermer = vi.fn();
    const donnees: DonneesReunion = {
      projetId: 5,
      projet: "Supervision d'un réseau",
      debutAnnee: '2026-10-01',
      finAnnee: '2027-07-31',
      reunion: existante,
    };
    TestBed.configureTestingModule({
      imports: [ReunionDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: donnees },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ReunionDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }
  afterEach(() => http.verify());

  function saisir(champ: HTMLInputElement | HTMLTextAreaElement, texte: string) {
    champ.value = texte;
    champ.dispatchEvent(new Event('input'));
  }

  function enregistrer(el: HTMLElement) {
    (el.querySelector('button[type=submit]') as HTMLButtonElement).click();
  }

  function bouton(el: HTMLElement, texte: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes(texte),
    ) as HTMLButtonElement;
  }

  it('consigne une nouvelle réunion avec ses tâches', () => {
    const { fixture, el } = creer();
    expect(el.querySelector('h2')?.textContent).toContain('Consigner une réunion');
    expect(el.textContent).toContain('Les membres du groupe reçoivent le compte rendu par e-mail.');
    const date = el.querySelector('input[type=date]') as HTMLInputElement;
    expect(date.value).toBe(aujourdhui());
    expect(date.min).toBe('2026-10-01');
    expect(date.max).toBe(aujourdhui());
    saisir(date, '2026-12-15');
    saisir(el.querySelector('textarea') as HTMLTextAreaElement, '  Revue de la conception.  ');
    bouton(el, 'Ajouter une tâche').click();
    bouton(el, 'Ajouter une tâche').click();
    fixture.detectChanges();
    const lignes = el.querySelectorAll('.tache');
    expect(lignes.length).toBe(2);
    saisir(lignes[0].querySelector('input:not([type=date])') as HTMLInputElement, ' Rédiger ');
    saisir(lignes[0].querySelector('input[type=date]') as HTMLInputElement, '2026-12-22');
    saisir(lignes[1].querySelector('input:not([type=date])') as HTMLInputElement, 'Tester');
    enregistrer(el);

    const requete = http.expectOne('/api/reunions/projets/5');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      date: '2026-12-15',
      resume: 'Revue de la conception.',
      taches: [
        { id: null, libelle: 'Rédiger', echeance: '2026-12-22' },
        { id: null, libelle: 'Tester', echeance: null },
      ],
    });
    requete.flush({ ...reunion, id: 3 });
    expect(fermer).toHaveBeenCalledWith(expect.objectContaining({ id: 3 }));
  });

  it('corrige un compte rendu en gardant les tâches conservées', () => {
    const { fixture, el } = creer(reunion);
    expect(el.querySelector('h2')?.textContent).toContain('Corriger le compte rendu');
    expect(el.textContent).toContain('aucun e-mail n');
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(
      'Plan du rapport validé.',
    );
    (el.querySelector('button[aria-label="Retirer la tâche 2"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    enregistrer(el);

    const requete = http.expectOne('/api/reunions/2');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      date: '2026-12-10',
      resume: 'Plan du rapport validé.',
      taches: [{ id: 11, libelle: 'Corriger le diagramme', echeance: '2026-12-12' }],
    });
    requete.flush(reunion);
    expect(fermer).toHaveBeenCalledWith(reunion);
  });

  it('refuse un résumé ou une tâche faits d’espaces', () => {
    const { fixture, el } = creer();
    saisir(el.querySelector('textarea') as HTMLTextAreaElement, '   ');
    bouton(el, 'Ajouter une tâche').click();
    fixture.detectChanges();
    saisir(el.querySelector('.tache input') as HTMLInputElement, '  ');
    enregistrer(el);
    fixture.detectChanges();

    http.expectNone('/api/reunions/projets/5');
    expect(el.textContent).toContain('Résumez la réunion.');
    expect(el.textContent).toContain('Décrivez la tâche.');
    expect(fermer).not.toHaveBeenCalled();
  });

  it('montre le refus du serveur', () => {
    const { fixture, el } = creer();
    saisir(el.querySelector('textarea') as HTMLTextAreaElement, 'Point.');
    enregistrer(el);
    http
      .expectOne('/api/reunions/projets/5')
      .flush(
        { detail: 'Une réunion se consigne une fois tenue : sa date ne peut pas être à venir.' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('sa date ne peut pas');
    expect(fermer).not.toHaveBeenCalled();
    expect((el.querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBe(false);
  });

  it('limite une réunion à 20 tâches', () => {
    const { fixture, el } = creer();
    for (let i = 0; i < 21; i++) {
      bouton(el, 'Ajouter une tâche').click();
      fixture.detectChanges();
    }
    expect(el.querySelectorAll('.tache').length).toBe(20);
    expect(bouton(el, 'Ajouter une tâche').disabled).toBe(true);
    expect(el.textContent).toContain('Tâches (20 / 20)');
  });
});

describe('aujourdhui', () => {
  it('donne la date locale au format aaaa-mm-jj', () => {
    expect(aujourdhui(new Date(2026, 0, 5, 23, 30))).toBe('2026-01-05');
  });
});
