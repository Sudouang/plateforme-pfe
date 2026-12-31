import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { vi } from 'vitest';
import { provideRouter } from '@angular/router';
import { Binome, etatGroupe } from './binome';
import { Etudiant, MonBinome, normaliser } from './binome.api';
import { Confirmation } from '../commun/confirmation';
import { of } from 'rxjs';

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
  dernierRefus: null,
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

  it('fige le groupe de celui qui reprend un projet (US-80)', async () => {
    const repris = { ...seul, reprisDe: '2024-2025' };
    const el = (await ouvrir(repris, [])).nativeElement as HTMLElement;
    expect(el.textContent).toContain('Vous reprenez votre projet de 2024-2025');
    expect(el.textContent).toContain('Vous réalisez ce projet seul.');
    expect(bouton(el, "Envoyer l'invitation")).toBeUndefined();
    expect(etatGroupe(repris).libelle).toBe('PFE réalisé seul');
  });

  it('ne propose pas de binôme à celui qui a déjà soutenu (US-80)', async () => {
    const el = (await ouvrir({ ...seul, dejaSoutenu: '2024-2025' }, []))
      .nativeElement as HTMLElement;
    expect(el.textContent).toContain('Vous avez soutenu votre projet en 2024-2025');
    expect(el.textContent).not.toContain('Invitations reçues');
    expect(bouton(el, "Envoyer l'invitation")).toBeUndefined();
  });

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

  it("dit l'état du groupe par une étiquette avec texte, et compte les invitations (US-67)", async () => {
    const fixture = await ouvrir({
      ...enAttente,
      invitationsRecues: [{ id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' }],
    });
    const el = fixture.nativeElement as HTMLElement;
    const etiquette = el.querySelector('#titre-groupe')!.closest('app-en-tete-carte')!;
    const etat = etiquette.querySelector('app-etiquette.etat-groupe')!;
    expect(etat.getAttribute('data-etat')).toBe('info');
    expect(etat.textContent).toContain('Invitation en attente');
    expect(el.querySelector('#titre-recues .compteur')?.textContent).toBe('1');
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

  it('accepte une invitation reçue après confirmation', async () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    const recue = { id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' };
    const autre = { id: 4, etudiant: zara, dateEnvoi: '2026-01-15T08:00:00Z' };
    const fixture = await ouvrir({ ...seul, invitationsRecues: [recue, autre] }, []);
    const el = fixture.nativeElement as HTMLElement;

    bouton(el, 'Accepter')!.click();
    const message = confirmation.mock.calls[0][0].message;
    expect(message).toContain('Former un binôme avec Yacoub Ali ?');
    expect(message).toContain('Vos autres invitations en attente seront annulées.');
    const requete = http.expectOne('/api/binome/invitations/3/acceptation');
    expect(requete.request.method).toBe('POST');
    requete.flush({ ...seul, membres: [yacoub, fatime], complet: true });
    fixture.detectChanges();
    expect(el.textContent).toContain('Vous formez un binôme');
    expect(bouton(el, 'Accepter')).toBeUndefined();
    confirmation.mockRestore();
  });

  it("n'accepte rien si l'étudiant renonce", async () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    const recue = { id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' };
    const fixture = await ouvrir({ ...seul, invitationsRecues: [recue] }, []);
    const el = fixture.nativeElement as HTMLElement;
    bouton(el, 'Accepter')!.click();
    expect(confirmation.mock.calls[0][0].message).not.toContain('autres invitations');
    http.expectNone('/api/binome/invitations/3/acceptation');
    expect(bouton(el, 'Accepter')).toBeDefined();
    confirmation.mockRestore();
  });

  it('refuse une invitation avec un message facultatif', async () => {
    const recue = { id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' };
    const fixture = await ouvrir({ ...seul, invitationsRecues: [recue] }, []);
    const el = fixture.nativeElement as HTMLElement;

    bouton(el, 'Refuser')!.click();
    fixture.detectChanges();
    const champ = el.querySelector('textarea')!;
    expect(champ.getAttribute('maxlength')).toBe('500');
    champ.value = '  Je travaille déjà avec Zara.  ';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(el.textContent).toContain('32 / 500');

    bouton(el, 'Confirmer le refus')!.click();
    const requete = http.expectOne('/api/binome/invitations/3/refus');
    expect(requete.request.body).toEqual({ motif: 'Je travaille déjà avec Zara.' });
    requete.flush(seul);
    http.expectOne('/api/binome/camarades').flush([]);
    fixture.detectChanges();
    expect(el.textContent).toContain('Aucune invitation reçue.');
  });

  it('refuse sans message, ou renonce à refuser', async () => {
    const recue = { id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' };
    const fixture = await ouvrir({ ...seul, invitationsRecues: [recue] }, []);
    const el = fixture.nativeElement as HTMLElement;
    bouton(el, 'Refuser')!.click();
    fixture.detectChanges();
    bouton(el, 'Annuler')!.click();
    fixture.detectChanges();
    expect(el.querySelector('textarea')).toBeNull();

    bouton(el, 'Refuser')!.click();
    fixture.detectChanges();
    bouton(el, 'Confirmer le refus')!.click();
    http.expectOne('/api/binome/invitations/3/refus').flush(seul);
    http.expectOne('/api/binome/camarades').flush([]);
  });

  it("recharge l'état quand l'invitation n'attend plus de réponse", async () => {
    const recue = { id: 3, etudiant: yacoub, dateEnvoi: '2026-01-14T08:00:00Z' };
    const fixture = await ouvrir({ ...seul, invitationsRecues: [recue] }, []);
    const el = fixture.nativeElement as HTMLElement;
    bouton(el, 'Refuser')!.click();
    fixture.detectChanges();
    bouton(el, 'Confirmer le refus')!.click();
    http
      .expectOne('/api/binome/invitations/3/refus')
      .flush(
        { detail: "Cette invitation n'existe pas ou n'attend plus de réponse." },
        { status: 404, statusText: 'Not Found' },
      );
    http.expectOne('/api/binome').flush(seul);
    http.expectOne('/api/binome/camarades').flush([]);
    fixture.detectChanges();
    expect(el.textContent).toContain('Aucune invitation reçue.');
  });

  it("montre à l'auteur le dernier refus et son motif", async () => {
    const fixture = await ouvrir(
      {
        ...seul,
        dernierRefus: {
          etudiant: zara,
          date: '2026-01-16T09:00:00Z',
          motif: 'Je travaille déjà avec Yacoub.',
        },
      },
      [yacoub],
    );
    const el = fixture.nativeElement as HTMLElement;
    const refus = el.querySelector('.refus')!;
    expect(refus.textContent).toContain(
      'Zara Mahamat a décliné votre invitation le 16 janvier 2026 :',
    );
    expect(refus.querySelector('q')!.textContent).toBe('Je travaille déjà avec Yacoub.');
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

describe('etatGroupe', () => {
  it('distingue binôme formé, invitation en attente, PFE seul et sans binôme', () => {
    const libelles = [
      { ...seul, membres: [fatime, zara], complet: true },
      enAttente,
      { ...seul, binomesAutorises: false },
      seul,
    ].map((e) => [etatGroupe(e).etat, etatGroupe(e).libelle]);
    expect(libelles).toEqual([
      ['succes', 'Binôme formé'],
      ['info', 'Invitation en attente'],
      ['neutre', 'PFE réalisé seul'],
      ['neutre', 'Sans binôme'],
    ]);
  });
});

describe('normaliser', () => {
  it('retire accents, majuscules et espaces en trop', () => {
    expect(normaliser('  Fatimé   HAROUN ')).toBe('fatime haroun');
  });
});
