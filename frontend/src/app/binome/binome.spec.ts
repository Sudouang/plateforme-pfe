import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { provideRouter } from '@angular/router';
import { Binome } from './binome';
import { Etudiant, MonBinome, normaliser } from './binome.api';

registerLocaleData(localeFr);

const fatime: Etudiant = { id: 1, prenom: 'Fatimé', nom: 'Haroun', matricule: null };
const zara: Etudiant = { id: 5, prenom: 'Zara', nom: 'Mahamat', matricule: 'GL-003' };
const yacoub: Etudiant = { id: 6, prenom: 'Yacoub', nom: 'Ali', matricule: 'GL-006' };

const seul: MonBinome = {
  annee: '2025-2026',
  filiere: 'GL',
  binomesAutorises: true,
  membres: [fatime],
  complet: false,
  invitationEnvoyee: null,
  invitationsRecues: [],
};

const enAttente: MonBinome = {
  ...seul,
  invitationEnvoyee: {
    id: 9,
    etudiant: { ...zara, matricule: null },
    dateEnvoi: '2026-01-15T10:30:00Z',
  },
};

function configurer() {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: LOCALE_ID, useValue: 'fr' },
    ],
  });
  return TestBed.inject(HttpTestingController);
}

function bouton(el: HTMLElement, libelle: string): HTMLButtonElement | undefined {
  return [...el.querySelectorAll('button')].find((b) => b.textContent!.includes(libelle));
}

describe('Binome', () => {
  let http: HttpTestingController;

  beforeEach(() => (http = configurer()));
  afterEach(() => http.verify());

  async function ouvrir(etat: MonBinome, camarades?: Etudiant[]) {
    const fixture = TestBed.createComponent(Binome);
    fixture.detectChanges();
    http.expectOne('/api/binome').flush(etat);
    if (camarades) {
      http.expectOne('/api/binome/camarades').flush(camarades);
    }
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('invite un camarade choisi dans la liste, cherché sans tenir compte des accents', async () => {
    const fixture = await ouvrir(seul, [yacoub, zara]);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Année 2025-2026, filière GL.');
    expect(el.textContent).toContain("Vous êtes seul pour l'instant.");
    const envoyer = bouton(el, "Envoyer l'invitation")!;
    expect(envoyer.disabled).toBe(true);

    const page = fixture.componentInstance;
    page['saisir']('ZARA  mahamat');
    expect(page['proposes']()).toEqual([zara]);
    page['saisir']('gl-006');
    expect(page['proposes']()).toEqual([yacoub]);
    page['choisir']({ option: { value: zara } } as MatAutocompleteSelectedEvent);
    fixture.detectChanges();
    expect(envoyer.disabled).toBe(false);

    envoyer.click();
    const requete = http.expectOne('/api/binome/invitation');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ etudiantId: 5 });
    requete.flush(enAttente);
    fixture.detectChanges();
    expect(el.textContent).toContain('Invitation envoyée à Zara Mahamat');
    expect(el.textContent).toContain('en attente de sa réponse');
    expect(el.querySelector('#camarade')).toBeNull();
  });

  it("annule l'invitation en attente puis propose à nouveau les camarades", async () => {
    const fixture = await ouvrir(enAttente);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('15 janvier 2026');

    bouton(el, "Annuler l'invitation")!.click();
    const requete = http.expectOne('/api/binome/invitation');
    expect(requete.request.method).toBe('DELETE');
    requete.flush(seul);
    http.expectOne('/api/binome/camarades').flush([zara]);
    fixture.detectChanges();
    expect(el.textContent).toContain("Vous êtes seul pour l'instant.");
  });

  it('affiche les invitations reçues et le binôme complet', async () => {
    const fixture = await ouvrir({
      ...seul,
      membres: [fatime, zara],
      complet: true,
      invitationsRecues: [{ id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' }],
    });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Vous formez un binôme');
    expect(el.textContent).toContain('Fatimé Haroun et');
    expect(el.textContent).toContain('Zara Mahamat.');
    expect(el.textContent).toContain('Yacoub Ali vous invite à former un binôme');
    expect(bouton(el, "Envoyer l'invitation")).toBeUndefined();
  });

  it('affiche le refus du serveur', async () => {
    const fixture = await ouvrir(seul, [zara]);
    const el = fixture.nativeElement as HTMLElement;
    fixture.componentInstance['choisir']({
      option: { value: zara },
    } as MatAutocompleteSelectedEvent);
    fixture.detectChanges();
    bouton(el, "Envoyer l'invitation")!.click();
    http
      .expectOne('/api/binome/invitation')
      .flush({ detail: 'Zara Mahamat a déjà un binôme.' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain(
      'Zara Mahamat a déjà un binôme.',
    );
  });

  it("n'offre aucune invitation quand la filière interdit les binômes", async () => {
    const fixture = await ouvrir({ ...seul, binomesAutorises: false });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('les PFE de la filière GL se réalisent seuls');
    expect(el.querySelector('#camarade')).toBeNull();
    expect(bouton(el, "Envoyer l'invitation")).toBeUndefined();
  });

  it("n'affiche rien d'autre que l'erreur si l'état ne se charge pas", async () => {
    const fixture = TestBed.createComponent(Binome);
    fixture.detectChanges();
    http
      .expectOne('/api/binome')
      .flush(
        { detail: "Votre compte n'est rattaché à aucune filière : contactez l'administrateur." },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('aucune filière');
    expect(el.textContent).not.toContain('Mon groupe');
  });
});

describe('normaliser', () => {
  it('retire accents, majuscules et espaces en trop', () => {
    expect(normaliser('  Fatimé   HAROUN ')).toBe('fatime haroun');
  });
});
