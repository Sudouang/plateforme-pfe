import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';
import { Confirmation } from '../../commun/confirmation';
import { SalleDialog } from './salle-dialog';
import { Salles } from './salles';
import { Salle } from './salles.api';

const salleA: Salle = {
  id: 1,
  nom: 'Salle A',
  capacite: 30,
  equipement: 'Vidéoprojecteur',
  actif: true,
};
const amphi: Salle = { id: 2, nom: 'Amphithéâtre', capacite: 120, equipement: null, actif: true };
const salleC: Salle = { id: 3, nom: 'Salle C', capacite: 40, equipement: null, actif: false };

function saisir(el: HTMLElement, selecteur: string, valeur: string) {
  const champ = el.querySelector<HTMLInputElement>(selecteur)!;
  champ.value = valeur;
  champ.dispatchEvent(new Event('input'));
  champ.dispatchEvent(new Event('blur'));
}

describe('Salles', () => {
  let http: HttpTestingController;

  function configurer() {
    TestBed.configureTestingModule({
      imports: [Salles],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Salles);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function creer(salles: Salle[]) {
    const { fixture, el } = configurer();
    http.expectOne('/api/admin/salles').flush(salles);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el };
  }

  const noms = (el: HTMLElement) =>
    Array.from(el.querySelectorAll('tbody tr th')).map((th) => th.textContent?.trim());

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('affiche chaque salle, sa capacité, son équipement et son statut en toutes lettres', async () => {
    const { el } = await creer([salleA, amphi, salleC]);
    const lignes = el.querySelectorAll('tbody tr');
    expect(lignes).toHaveLength(3);
    expect(lignes[0].textContent).toContain('Amphithéâtre');
    expect(lignes[0].textContent).toContain('120 places');
    expect(lignes[0].textContent).toContain('—');
    expect(lignes[1].textContent).toContain('Vidéoprojecteur');
    // L'état n'est pas donné par la couleur seule (BNF-07) : il est écrit.
    expect(lignes[1].querySelector('app-etiquette')?.textContent).toContain('Active');
    expect(lignes[2].querySelector('app-etiquette')?.textContent).toContain('Désactivée');
    expect(el.querySelector('button[aria-label="Réactiver Salle C"]')).not.toBeNull();
  });

  it('trie les salles par nom par défaut, puis par capacité', async () => {
    const { fixture, el } = await creer([salleA, amphi, salleC]);
    expect(noms(el)).toEqual(['Amphithéâtre', 'Salle A', 'Salle C']);

    const capacite = el.querySelectorAll<HTMLElement>('th.colonne-triable')[1];
    capacite.querySelector('button')!.click();
    await fixture.whenStable();
    expect(noms(el)).toEqual(['Salle A', 'Salle C', 'Amphithéâtre']);
    expect(capacite.getAttribute('aria-sort')).toBe('ascending');
  });

  it('annonce le chargement, puis la liste vide', async () => {
    const { fixture, el } = configurer();
    expect(el.querySelector('tbody app-chargement')).not.toBeNull();
    http.expectOne('/api/admin/salles').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('tbody app-etat-vide')?.textContent).toContain('Aucune salle');
  });

  it("affiche l'erreur de chargement et permet de réessayer", async () => {
    const { fixture, el } = configurer();
    http
      .expectOne('/api/admin/salles')
      .flush({ detail: 'Serveur indisponible.' }, { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Serveur indisponible.');

    el.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    http.expectOne('/api/admin/salles').flush([salleA]);
  });

  it('désactive une salle après confirmation', async () => {
    const { fixture, el } = await creer([salleA]);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    el.querySelector<HTMLButtonElement>('button[aria-label="Désactiver Salle A"]')!.click();
    expect(confirmation.mock.calls[0][0].message).toContain('ne sera plus proposée');

    const req = http.expectOne({ method: 'PATCH', url: '/api/admin/salles/1/activation' });
    expect(req.request.body).toEqual({ actif: false });
    req.flush({ ...salleA, actif: false });
    await fixture.whenStable();
    http.expectOne('/api/admin/salles').flush([{ ...salleA, actif: false }]);
  });

  it("ne désactive rien si l'administrateur annule", async () => {
    const { el } = await creer([salleA]);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    el.querySelector<HTMLButtonElement>('button[aria-label="Désactiver Salle A"]')!.click();
    http.expectNone('/api/admin/salles/1/activation');
    expect(confirmation).toHaveBeenCalledTimes(1);
    expect(el.querySelector('button[aria-label="Désactiver Salle A"]')).not.toBeNull();
  });

  it('réactive une salle sans demander de confirmation', async () => {
    const { fixture, el } = await creer([salleC]);
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander');
    el.querySelector<HTMLButtonElement>('button[aria-label="Réactiver Salle C"]')!.click();
    expect(confirmation).not.toHaveBeenCalled();

    const req = http.expectOne({ method: 'PATCH', url: '/api/admin/salles/3/activation' });
    expect(req.request.body).toEqual({ actif: true });
    req.flush({ ...salleC, actif: true });
    await fixture.whenStable();
    http.expectOne('/api/admin/salles').flush([{ ...salleC, actif: true }]);
  });
});

describe('SalleDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer(existante: Salle | null = null) {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [SalleDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: existante },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(SalleDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const soumettre = (el: HTMLElement) =>
    el.querySelector('form')!.dispatchEvent(new Event('submit'));

  afterEach(() => http.verify());

  it('crée une salle ; un équipement vide est envoyé comme absent', async () => {
    const { fixture, el } = creer();
    expect(el.textContent).toContain('Nouvelle salle');
    saisir(el, 'input[formcontrolname=nom]', 'Salle D');
    saisir(el, 'input[formcontrolname=capacite]', '25');
    saisir(el, 'input[formcontrolname=equipement]', '   ');
    soumettre(el);

    const req = http.expectOne({ method: 'POST', url: '/api/admin/salles' });
    expect(req.request.body).toEqual({ nom: 'Salle D', capacite: 25, equipement: null });
    const creee: Salle = { id: 4, nom: 'Salle D', capacite: 25, equipement: null, actif: true };
    req.flush(creee);
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalledWith(creee);
  });

  it('modifie une salle existante', async () => {
    const { fixture, el } = creer(salleA);
    expect(el.textContent).toContain('Modifier la salle');
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=equipement]')!.value).toBe(
      'Vidéoprojecteur',
    );
    saisir(el, 'input[formcontrolname=capacite]', '35');
    soumettre(el);

    const req = http.expectOne({ method: 'PUT', url: '/api/admin/salles/1' });
    expect(req.request.body).toEqual({
      nom: 'Salle A',
      capacite: 35,
      equipement: 'Vidéoprojecteur',
    });
    req.flush({ ...salleA, capacite: 35 });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
  });

  it("refuse une capacité nulle ou un nom vide sans appeler l'API", () => {
    const { fixture, el } = creer();
    saisir(el, 'input[formcontrolname=capacite]', '0');
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/admin/salles');
    expect(el.textContent).toContain('Saisissez le nom de la salle.');
    expect(el.textContent).toContain('De 1 à 1000.');
  });

  it('affiche le refus du serveur', async () => {
    const { fixture, el } = creer();
    saisir(el, 'input[formcontrolname=nom]', 'Salle A');
    soumettre(el);
    http
      .expectOne('/api/admin/salles')
      .flush(
        { detail: 'Une salle porte déjà le nom « Salle A ».' },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('porte déjà le nom');
    expect(fermer).not.toHaveBeenCalled();
  });
});
