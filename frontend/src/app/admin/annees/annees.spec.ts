import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Annee } from '../../core/annee/annee-active.service';
import { AnneeDialog, anneeSuivante } from './annee-dialog';
import { Annees } from './annees';
import { Confirmation } from '../../commun/confirmation';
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

  it("active une année après confirmation et met à jour l'année affichée partout", async () => {
    const { fixture, el } = await creer([a2026, a2025]);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    el.querySelector<HTMLButtonElement>(
      'button[aria-label="Rendre active l’année 2026-2027"]',
    )!.click();
    expect(confirmation.mock.calls[0][0].message).toContain('2025-2026 ne le sera plus');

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
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    el.querySelector<HTMLButtonElement>(
      'button[aria-label="Rendre active l’année 2026-2027"]',
    )!.click();
    expect(confirmation).toHaveBeenCalledOnce();
    http.expectNone('/api/admin/annees/2/activation');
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
