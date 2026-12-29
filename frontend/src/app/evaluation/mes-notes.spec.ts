import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { lireNote, MesNotes } from './mes-notes';
import { FicheNotes } from './mes-notes.api';

registerLocaleData(localeFr);

const URL = '/api/soutenances/7/mes-notes';

const fiche = (surcharge: Partial<FicheNotes> = {}): FicheNotes => ({
  soutenanceId: 7,
  filiereCode: 'RT',
  projet: 'Annuaire LDAP',
  etudiants: ['Abdel Mahamat', 'Fatimé Ali'],
  date: '2027-06-14',
  heureDebut: '08:00:00',
  heureFin: '09:00:00',
  salle: 'Salle A',
  role: 'PRESIDENT',
  ouverte: true,
  valideeLe: null,
  versionGrille: 3,
  criteres: [
    { id: 11, libelle: 'Rapport', ponderation: 60, note: 12.5, modifieeLe: '2027-06-14T07:20:00Z' },
    { id: 12, libelle: 'Oral', ponderation: 40, note: null, modifieeLe: null },
  ],
  ...surcharge,
});

describe('lireNote', () => {
  it('accepte la virgule et le point, au quart de point', () => {
    expect(['0', '20', '12,25', ' 9.5 ', '7,75', '12,50'].map(lireNote)).toEqual([
      0, 20, 12.25, 9.5, 7.75, 12.5,
    ]);
  });

  it('distingue la case vide de la saisie fausse', () => {
    expect(lireNote('  ')).toBeNull();
    for (const faux of ['20,25', '-1', '12,3', '12,125', 'abc', '1e1', '12,', '100']) {
      expect(lireNote(faux), faux).toBeUndefined();
    }
  });
});

describe('MesNotes', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<MesNotes>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MesNotes);
    fixture.componentRef.setInput('soutenanceId', '7');
    // Dans le document : sinon aucun élément ne peut recevoir le focus.
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  });
  afterEach(() => {
    http.verify();
    fixture.nativeElement.remove();
  });

  async function rendre(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
  }

  async function ouvrir(f: FicheNotes = fiche()): Promise<void> {
    http.expectOne(URL).flush(f);
    await rendre();
  }

  const el = () => fixture.nativeElement as HTMLElement;
  const texte = (selecteur: string) =>
    el().querySelector(selecteur)?.textContent?.replace(/\s+/g, ' ').trim();
  const cases = () => [...el().querySelectorAll('input')];

  async function saisir(rang: number, valeur: string): Promise<void> {
    cases()[rang].value = valeur;
    cases()[rang].dispatchEvent(new Event('input'));
    await rendre();
  }

  async function cliquer(nom: string): Promise<void> {
    const bouton = [...el().querySelectorAll('button')].find((b) => b.textContent?.trim() === nom);
    expect(bouton, nom).toBeDefined();
    bouton!.click();
    await rendre();
  }

  it('montre la soutenance, les notes partielles et la date de chaque note', async () => {
    await ouvrir();
    expect(texte('.soutenance')).toContain('Annuaire LDAP');
    expect(texte('.soutenance')).toContain('lundi 14 juin 2027, 08:00 – 09:00, Salle A');
    expect(texte('.soutenance')).toContain('Votre rôle : Président');
    expect(cases().map((c) => c.value)).toEqual(['12,5', '']);
    expect(texte('.avancement')).toContain('1 critère noté sur 2');
    expect(texte('#etat-11')).toBe('Modifiée le 14 juin 2027 à 08:20');
    expect(texte('#etat-12')).toBe('Pas encore notée');
    expect(texte('label[for=note-11]')).toBe('Rapport (60 % de la note)');
  });

  it("n'envoie que les notes changées, avec celle affichée avant", async () => {
    await ouvrir();
    await saisir(1, '14,75');
    expect(texte('.avancement')).toContain('2 critères notés sur 2');
    expect(texte('.pied')).toContain('Modifications non enregistrées');
    await cliquer('Enregistrer');
    const requete = http.expectOne(URL);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      versionGrille: 3,
      notes: [{ critereId: 12, valeur: 14.75, precedente: null }],
    });
    const enregistree = fiche();
    enregistree.criteres[1].note = 14.75;
    requete.flush(enregistree);
    await rendre();
    expect(cases()[1].value).toBe('14,75');
    expect(texte('.pied')).not.toContain('Modifications non enregistrées');
    expect(document.body.textContent).toContain('Notes enregistrées : 2 critères notés sur 2.');
  });

  it('efface une note quand la case est vidée, sans en faire un zéro', async () => {
    await ouvrir();
    await saisir(0, '');
    await cliquer('Enregistrer');
    const requete = http.expectOne(URL);
    expect(requete.request.body.notes).toEqual([{ critereId: 11, valeur: null, precedente: 12.5 }]);
    requete.flush(fiche());
  });

  it("explique une saisie fausse près de la case et n'envoie rien", async () => {
    await ouvrir();
    await saisir(1, '12,3');
    expect(cases()[1].getAttribute('aria-invalid')).toBe('false');
    await cliquer('Enregistrer');
    expect(cases()[1].getAttribute('aria-invalid')).toBe('true');
    expect(cases()[1].getAttribute('aria-describedby')).toContain('etat-12');
    expect(texte('#etat-12')).toContain('Entre 0 et 20, par quarts de point');
    expect(document.activeElement).toBe(cases()[1]);
    await cliquer('Annuler');
    expect(cases().map((c) => c.value)).toEqual(['12,5', '']);
  });

  it('avertit quand la note a changé ailleurs, garde la saisie et propose de recharger', async () => {
    await ouvrir();
    await saisir(0, '8');
    await cliquer('Enregistrer');
    http
      .expectOne(URL)
      .flush({ detail: 'Changée ailleurs.' }, { status: 409, statusText: 'Conflict' });
    await rendre();
    expect(texte('[role=alert]')).toContain('Changée ailleurs.');
    expect(document.activeElement).toBe(el().querySelector('[role=alert]'));
    expect(cases()[0].value).toBe('8');
    await cliquer('Recharger mes notes');
    await ouvrir();
    expect(cases()[0].value).toBe('12,5');
    expect(el().querySelector('[role=alert]')).toBeNull();
  });

  it("dit quand la saisie s'ouvre et montre déjà les critères", async () => {
    await ouvrir(fiche({ ouverte: false }));
    expect(texte('[data-fermee]')).toContain(
      "La saisie s'ouvrira le lundi 14 juin 2027 à 08:00, heure de N'Djamena.",
    );
    expect(texte('.criteres')).toContain('Rapport 60 %');
    expect(cases()).toHaveLength(0);
    await cliquer('Actualiser');
    await ouvrir();
    expect(cases()).toHaveLength(2);
  });

  it('invite à contacter le responsable si la filière n’a pas de grille', async () => {
    await ouvrir(fiche({ versionGrille: null, criteres: [] }));
    expect(texte('app-etat-vide')).toContain('Contactez le responsable de la filière.');
    expect(cases()).toHaveLength(0);
  });

  it('affiche un refus de lecture et permet de réessayer', async () => {
    http
      .expectOne(URL)
      .flush({ detail: "N'existe pas." }, { status: 404, statusText: 'Not Found' });
    await rendre();
    expect(texte('[role=alert]')).toContain("N'existe pas.");
    await cliquer('Réessayer');
    await ouvrir();
    expect(cases()).toHaveLength(2);
  });

  it('passe en lecture seule une fois les notes validées', async () => {
    await ouvrir(fiche({ valideeLe: '2027-06-15T07:20:00Z' }));

    expect(texte('[data-validee]')).toContain('Notes validées le 15 juin 2027 à 08:20');
    expect(cases()).toHaveLength(0);
    expect(el().querySelector('form')).toBeNull();
    expect(texte('.criteres li')).toBe('Rapport (60 % de la note) 12,5 / 20');
  });

  it('propose de recharger, puis montre la lecture seule, si la validation passe avant la saisie', async () => {
    await ouvrir();
    await saisir(0, '14');
    el().querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    http
      .expectOne(URL)
      .flush(
        { detail: 'Les notes de cette soutenance ont été validées.' },
        { status: 409, statusText: 'Conflict' },
      );
    await rendre();
    expect(texte('.alerte')).toContain('ont été validées.');

    el().querySelector<HTMLButtonElement>('.alerte button')!.click();
    await ouvrir(fiche({ valideeLe: '2027-06-15T07:20:00Z' }));
    expect(el().querySelector('.alerte')).toBeNull();
    expect(cases()).toHaveLength(0);
    expect(texte('.criteres li')).toContain('12,5 / 20');
  });
});
