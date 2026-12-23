import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';
import { Confirmation } from '../commun/confirmation';
import { genererCreneaux } from './creneaux';
import { DonneesPeriodeDialog, PeriodeDialog } from './periode-dialog';
import { parJour, Periodes } from './periodes';
import { Creneau, PeriodeFiliere, Periodes as Vue, ValeursParDefaut } from './periodes.api';

registerLocaleData(localeFr);

const DEFAUTS: ValeursParDefaut = {
  heureDebut: '08:00:00',
  heureFin: '17:00:00',
  dureeMinutes: 45,
  jours: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
  dureeMinMinutes: 15,
  dureeMaxMinutes: 240,
  joursMax: 31,
};

const REGLAGES = {
  dateDebut: '2027-01-04',
  dateFin: '2027-01-08',
  heureDebut: '08:00:00',
  heureFin: '17:00:00',
  dureeMinutes: 45,
  jours: DEFAUTS.jours,
  pauseDebut: '12:00:00',
  pauseFin: '13:00:00',
};

const creneaux: Creneau[] = genererCreneaux(REGLAGES).map((p, i) => ({
  id: i + 1,
  date: p.date,
  heureDebut: `${p.debut}:00`,
  heureFin: `${p.fin}:00`,
}));

const rtAvec: PeriodeFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  periode: { ...REGLAGES, decideur: 'Brahim Oumar', dateDecision: '2026-12-23T10:00:00Z' },
  creneaux,
  soutenancesPlanifiees: null,
};
const glSans: PeriodeFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  periode: null,
  creneaux: [],
  soutenancesPlanifiees: null,
};

const vue: Vue = {
  annee: '2026-2027',
  debutAnnee: '2026-10-01',
  finAnnee: '2027-07-31',
  defauts: DEFAUTS,
  filieres: [glSans, rtAvec],
};

describe('Periodes', () => {
  let http: HttpTestingController;

  function configurer() {
    TestBed.configureTestingModule({
      imports: [Periodes],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Periodes);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  async function creer(v: Vue) {
    const { fixture, el } = configurer();
    http.expectOne('/api/soutenances/periodes').flush(v);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, el };
  }

  afterEach(() => http.verify());

  it('affiche une carte par filière, avec ou sans période', async () => {
    const { el } = await creer(vue);
    const cartes = el.querySelectorAll('section.bloc');
    expect(cartes).toHaveLength(2);
    expect(cartes[0].textContent).toContain('Aucune période définie');
    expect(el.querySelector('button[aria-label="Définir la période de GL"]')).not.toBeNull();
    expect(el.querySelector('button[aria-label="Modifier la période de RT"]')).not.toBeNull();
  });

  it('résume la période et liste les créneaux par jour', async () => {
    const { el } = await creer(vue);
    const rt = el.querySelectorAll('section.bloc')[1];
    expect(rt.textContent).toContain('08:00 – 17:00');
    expect(rt.textContent).toContain('45 min');
    expect(rt.textContent).toContain('lundi à vendredi');
    expect(rt.textContent).toContain('12:00 – 13:00');
    expect(rt.textContent).toContain('50 créneaux');
    expect(rt.textContent).toContain('Brahim Oumar');
    const lignes = rt.querySelectorAll('tbody tr');
    expect(lignes).toHaveLength(5);
    expect(lignes[0].querySelector('th')?.textContent).toContain('lundi 4 janvier');
    expect(lignes[0].textContent).toContain('10');
    expect(lignes[0].textContent).toContain('13:00');
  });

  it("affiche l'erreur de chargement et permet de réessayer", async () => {
    const { fixture, el } = configurer();
    http
      .expectOne('/api/soutenances/periodes')
      .flush(
        { detail: "Vous n'êtes responsable d'aucune filière active." },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('aucune filière active');
    el.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    http.expectOne('/api/soutenances/periodes').flush(vue);
  });

  it('regroupe les créneaux par jour', () => {
    const jours = parJour(creneaux);
    expect(jours.map((j) => j.date)).toEqual([
      '2027-01-04',
      '2027-01-05',
      '2027-01-06',
      '2027-01-07',
      '2027-01-08',
    ]);
    expect(jours[0].creneaux).toHaveLength(10);
  });
});

describe('PeriodeDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer(filiere: PeriodeFiliere) {
    fermer = vi.fn();
    const data: DonneesPeriodeDialog = {
      filiere,
      defauts: DEFAUTS,
      annee: vue.annee,
      debutAnnee: vue.debutAnnee,
      finAnnee: vue.finAnnee,
    };
    TestBed.configureTestingModule({
      imports: [PeriodeDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: data },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(PeriodeDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  function saisir(el: HTMLElement, nom: string, valeur: string) {
    const champ = el.querySelector<HTMLInputElement>(`input[formcontrolname=${nom}]`)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
    champ.dispatchEvent(new Event('blur'));
  }

  const apercu = (el: HTMLElement) => el.querySelector('.apercu')?.textContent?.trim() ?? '';
  const soumettre = (el: HTMLElement) =>
    el.querySelector('form')!.dispatchEvent(new Event('submit'));

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('propose les valeurs par défaut du serveur et annonce le nombre de créneaux', async () => {
    const { fixture, el } = creer(glSans);
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=heureDebut]')!.value).toBe(
      '08:00',
    );
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=dureeMinutes]')!.value).toBe(
      '45',
    );
    const coches = Array.from(el.querySelectorAll<HTMLInputElement>('mat-checkbox input')).map(
      (c) => c.checked,
    );
    expect(coches).toEqual([true, true, true, true, true, false, false]);

    saisir(el, 'dateDebut', '2027-01-04');
    saisir(el, 'dateFin', '2027-01-10');
    fixture.detectChanges();
    expect(apercu(el)).toContain('60 créneaux sur 5 jours');

    saisir(el, 'pauseDebut', '12:00');
    saisir(el, 'pauseFin', '13:00');
    fixture.detectChanges();
    expect(apercu(el)).toContain('50 créneaux sur 5 jours');
  });

  it('ajoute le samedi coché, dans l’ordre de la semaine', async () => {
    const { fixture, el } = creer(glSans);
    saisir(el, 'dateDebut', '2027-01-04');
    saisir(el, 'dateFin', '2027-01-10');
    el.querySelectorAll<HTMLInputElement>('mat-checkbox input')[5].click();
    fixture.detectChanges();
    expect(apercu(el)).toContain('72 créneaux sur 6 jours');

    soumettre(el);
    const req = http.expectOne({ method: 'PUT', url: '/api/soutenances/periodes/1' });
    expect(req.request.body.jours).toEqual([...DEFAUTS.jours, 'SATURDAY']);
    expect(req.request.body.pauseDebut).toBeNull();
    expect(req.request.body.remplacer).toBe(false);
    req.flush({ ...glSans, creneaux });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
  });

  it('écrit le problème en toutes lettres et bloque l’envoi', () => {
    const { fixture, el } = creer(glSans);
    saisir(el, 'dateDebut', '2027-01-04');
    saisir(el, 'dateFin', '2027-02-10');
    fixture.detectChanges();
    expect(apercu(el)).toContain('ne peut pas dépasser 31 jours');

    saisir(el, 'dateFin', '2027-01-08');
    saisir(el, 'pauseDebut', '12:00');
    fixture.detectChanges();
    expect(apercu(el)).toContain('Indiquez le début et la fin de la pause');

    saisir(el, 'pauseFin', '18:00');
    fixture.detectChanges();
    expect(apercu(el)).toContain('comprise dans la journée');

    saisir(el, 'pauseDebut', '');
    saisir(el, 'pauseFin', '');
    saisir(el, 'dateFin', '2027-08-10');
    fixture.detectChanges();
    expect(apercu(el)).toContain("comprise dans l'année 2026-2027");
    expect(el.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
    soumettre(el);
    http.expectNone('/api/soutenances/periodes/1');
  });

  it('demande confirmation avant de régénérer des créneaux existants', async () => {
    const { fixture, el } = creer(rtAvec);
    expect(el.querySelector<HTMLInputElement>('input[formcontrolname=pauseDebut]')!.value).toBe(
      '12:00',
    );
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    saisir(el, 'pauseDebut', '');
    saisir(el, 'pauseFin', '');
    fixture.detectChanges();
    soumettre(el);

    expect(confirmation.mock.calls[0][0].message).toBe(
      'Les 50 créneaux actuels de RT seront remplacés par 60 nouveaux créneaux. Continuer ?',
    );
    const req = http.expectOne({ method: 'PUT', url: '/api/soutenances/periodes/2' });
    expect(req.request.body.remplacer).toBe(true);
    req.flush(rtAvec);
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
  });

  it('prévient que le planning brouillon qui utilise les créneaux sera supprimé', () => {
    const { el } = creer({ ...rtAvec, soutenancesPlanifiees: 12 });
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    soumettre(el);

    expect(confirmation.mock.calls[0][0].message).toBe(
      'Les 50 créneaux actuels de RT seront remplacés par 50 nouveaux créneaux. Le planning ' +
        'brouillon (12 soutenances) qui les utilise sera supprimé : il faudra le générer à ' +
        'nouveau. Continuer ?',
    );
    http.expectNone('/api/soutenances/periodes/2');
  });

  it("n'envoie rien si le responsable renonce à régénérer", () => {
    const { el } = creer(rtAvec);
    vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    soumettre(el);
    http.expectNone('/api/soutenances/periodes/2');
    expect(fermer).not.toHaveBeenCalled();
  });

  it('affiche le refus du serveur', async () => {
    const { fixture, el } = creer(glSans);
    saisir(el, 'dateDebut', '2027-01-04');
    saisir(el, 'dateFin', '2027-01-08');
    soumettre(el);
    http
      .expectOne('/api/soutenances/periodes/1')
      .flush(
        { detail: "La période doit être comprise dans l'année 2026-2027." },
        { status: 400, statusText: 'Bad Request' },
      );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('comprise dans');
    expect(fermer).not.toHaveBeenCalled();
  });
});
