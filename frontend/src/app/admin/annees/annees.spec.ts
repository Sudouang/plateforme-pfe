import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { Annee } from '../../core/annee/annee-active.service';
import { ActiverAnneeDialog } from './activer-annee-dialog';
import { AnneeDialog, anneeSuivante } from './annee-dialog';
import { Annees } from './annees';
import { ArchiverAnneeDialog } from './archiver-annee-dialog';
import { of } from 'rxjs';

registerLocaleData(localeFr);

const a2025: Annee = {
  id: 1,
  libelle: '2025-2026',
  dateDebut: '2025-10-01',
  dateFin: '2026-07-31',
  active: true,
};
const a2026: Annee = {
  id: 2,
  libelle: '2026-2027',
  dateDebut: '2026-10-01',
  dateFin: '2027-07-31',
  active: false,
};

function saisir(el: HTMLElement, selecteur: string, valeur: string) {
  const champ = el.querySelector<HTMLInputElement>(selecteur)!;
  champ.value = valeur;
  champ.dispatchEvent(new Event('input'));
  champ.dispatchEvent(new Event('blur'));
}

describe('Annees', () => {
  let http: HttpTestingController;

  async function creer(annees: Annee[]) {
    TestBed.configureTestingModule({
      imports: [Annees],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Annees);
    fixture.detectChanges();
    http.expectOne('/api/admin/annees').flush(annees);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it("affiche les années et ne propose d'activer que les inactives", async () => {
    const { el } = await creer([a2026, a2025]);
    const lignes = el.querySelectorAll('tbody tr');
    expect(lignes).toHaveLength(2);
    expect(lignes[1].textContent).toContain('Active');
    expect(lignes[1].textContent).toContain('1 octobre 2025');
    expect(el.querySelector('button[aria-label="Rendre active l’année 2025-2026"]')).toBeNull();
    expect(el.querySelector('button[aria-label="Rendre active l’année 2026-2027"]')).not.toBeNull();
  });

  it('trie les années dans le navigateur, la plus récente d’abord par défaut', async () => {
    const { fixture, el } = await creer([a2025, a2026]);
    const premiereColonne = () =>
      Array.from(el.querySelectorAll('tbody tr th')).map((th) => th.textContent?.trim());
    expect(premiereColonne()).toEqual(['2026-2027', '2025-2026']);
    const debut = el.querySelectorAll<HTMLElement>('th.colonne-triable')[1];
    expect(debut.getAttribute('aria-sort')).toBe('descending');

    debut.querySelector('button')!.click();
    await fixture.whenStable();
    expect(premiereColonne()).toEqual(['2025-2026', '2026-2027']);
    expect(debut.getAttribute('aria-sort')).toBe('ascending');
  });

  it('annonce le chargement dans le tableau, puis la liste vide (US-64)', async () => {
    TestBed.configureTestingModule({
      imports: [Annees],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Annees);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('tbody app-chargement[role=status]')?.textContent).toContain(
      'Chargement…',
    );
    expect(el.querySelector('tbody app-etat-vide')).toBeNull();

    http.expectOne('/api/admin/annees').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('tbody app-chargement')).toBeNull();
    expect(el.querySelector('tbody app-etat-vide')?.textContent).toContain(
      'Aucune année pour le moment.',
    );
  });

  it("signale l'absence d'année active", async () => {
    const { el } = await creer([]);
    expect(el.querySelector('[role=status]')?.textContent).toContain("Aucune année n'est active");
  });

  const bouton = (el: HTMLElement, nom: string) =>
    el.querySelector<HTMLButtonElement>(`button[aria-label="${nom}"]`);

  function repondre(reponse: unknown) {
    return vi
      .spyOn(MatDialog.prototype, 'open')
      .mockReturnValue({ afterClosed: () => of(reponse) } as never);
  }

  it("active une année après confirmation et met à jour l'année affichée partout", async () => {
    const { fixture, el } = await creer([a2026, a2025]);
    const ouvrir = repondre(true);
    bouton(el, 'Rendre active l’année 2026-2027')!.click();
    expect(ouvrir).toHaveBeenCalledWith(
      ActiverAnneeDialog,
      expect.objectContaining({ data: { nouvelle: a2026, actuelle: a2025 } }),
    );

    http
      .expectOne({ method: 'POST', url: '/api/admin/annees/2/activation' })
      .flush({ ...a2026, active: true });
    await fixture.whenStable();
    http.expectOne('/api/admin/annees').flush([
      { ...a2026, active: true },
      { ...a2025, active: false },
    ]);
    http.expectOne('/api/annees/active').flush({ ...a2026, active: true });
  });

  it("n'active rien si l'administrateur annule", async () => {
    const { el } = await creer([a2026, a2025]);
    const ouvrir = repondre(false);
    bouton(el, 'Rendre active l’année 2026-2027')!.click();
    expect(ouvrir).toHaveBeenCalledOnce();
    http.expectNone('/api/admin/annees/2/activation');
  });

  it("propose d'archiver une année inactive, puis recharge la liste (US-54)", async () => {
    const { fixture, el } = await creer([a2026, a2025]);
    expect(bouton(el, 'Archiver l’année 2025-2026')).toBeNull();
    const ouvrir = repondre({ ...a2026, archiveeLe: '2027-08-02T08:00:00Z' });
    bouton(el, 'Archiver l’année 2026-2027')!.click();
    expect(ouvrir).toHaveBeenCalledWith(
      ArchiverAnneeDialog,
      expect.objectContaining({ data: a2026 }),
    );
    http
      .expectOne('/api/admin/annees')
      .flush([{ ...a2026, archiveeLe: '2027-08-02T08:00:00Z' }, a2025]);
    await fixture.whenStable();
    fixture.detectChanges();

    const ligne = el.querySelector('tbody tr')!;
    expect(ligne.textContent).toContain('Archivée');
    expect(ligne.textContent).toContain('le 2 août 2027');
    expect(ligne.querySelectorAll('button')).toHaveLength(0);
  });

  it("ne recharge rien si l'archivage est abandonné", async () => {
    const { el } = await creer([a2026, a2025]);
    const ouvrir = repondre(undefined);
    bouton(el, 'Archiver l’année 2026-2027')!.click();
    expect(ouvrir).toHaveBeenCalledOnce();
    http.expectNone('/api/admin/annees');
  });
});

describe('anneeSuivante', () => {
  it("propose l'année qui suit la plus récente, d'octobre à juillet", () => {
    expect(anneeSuivante([a2025, a2026])).toEqual({
      libelle: '2027-2028',
      dateDebut: '2027-10-01',
      dateFin: '2028-07-31',
    });
  });
});

describe('AnneeDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [AnneeDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        {
          provide: MAT_DIALOG_DATA,
          useValue: { existante: null, aucuneActive: true, proposition: anneeSuivante([a2025]) },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AnneeDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => http.verify());

  it("pré-remplit l'année suivante et annonce qu'elle deviendra active", () => {
    const { el } = creer();
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=libelle]')!.value).toBe(
      '2026-2027',
    );
    expect(el.textContent).toContain('celle-ci le deviendra');
  });

  it("refuse un libellé mal formé sans appeler l'API", () => {
    const { fixture, el } = creer();
    saisir(el, 'input[formcontrolname=libelle]', '2026-2028');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    http.expectNone('/api/admin/annees');
    expect(el.textContent).toContain('Deux années qui se suivent');
  });

  it("enregistre puis ferme avec l'année créée", async () => {
    const { fixture, el } = creer();
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    const req = http.expectOne({ method: 'POST', url: '/api/admin/annees' });
    expect(req.request.body).toEqual({
      libelle: '2026-2027',
      dateDebut: '2026-10-01',
      dateFin: '2027-07-31',
    });
    req.flush(a2026);
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalledWith(a2026);
  });

  it('affiche le refus du serveur', async () => {
    const { fixture, el } = creer();
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    http
      .expectOne('/api/admin/annees')
      .flush(
        { detail: "Ces dates chevauchent l'année 2025-2026." },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('chevauchent');
  });
});
