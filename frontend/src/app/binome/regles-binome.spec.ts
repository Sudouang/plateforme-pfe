import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { ReglesBinome } from './regles-binome';
import { RegleFiliere, Regles } from './regles-binome.api';
import { Confirmation } from '../commun/confirmation';
import { of } from 'rxjs';

registerLocaleData(localeFr);

const rt: RegleFiliere = {
  filiereId: 2,
  code: 'RT',
  nom: 'Réseaux et télécommunications',
  binomesAutorises: true,
  decideur: null,
  dateDecision: null,
  binomesFormes: 1,
  invitationsEnAttente: 2,
};

const regles: Regles = { annee: '2025-2026', filieres: [rt] };

function bouton(el: HTMLElement, libelle: string): HTMLButtonElement | undefined {
  return [...el.querySelectorAll('button')].find((b) => b.textContent!.includes(libelle));
}

describe('ReglesBinome', () => {
  let http: HttpTestingController;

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
  });
  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  function ouvrir(r: Regles = regles) {
    const fixture = TestBed.createComponent(ReglesBinome);
    fixture.detectChanges();
    http.expectOne('/api/regles-binome').flush(r);
    fixture.detectChanges();
    return fixture;
  }

  it('interdit les binômes après une confirmation qui annonce les invitations annulées', () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(true));
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Année 2025-2026.');
    expect(el.textContent).toContain('Autorisés');

    bouton(el, 'Interdire les binômes')!.click();
    const message = confirmation.mock.calls[0][0].message;
    expect(message).toContain('2 invitations en attente seront annulées');
    expect(message).toContain('1 binôme déjà formé est conservé');
    const requete = http.expectOne('/api/regles-binome/2');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ binomesAutorises: false });
    requete.flush({
      ...rt,
      binomesAutorises: false,
      decideur: 'Brahim Oumar',
      dateDecision: '2026-01-20T09:00:00Z',
      invitationsEnAttente: 0,
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Interdits');
    expect(el.textContent).toContain('par Brahim Oumar, le 20 janvier 2026');
    expect(bouton(el, 'Autoriser les binômes')).toBeDefined();
  });

  it("n'envoie rien si le responsable renonce", () => {
    const confirmation = vi.spyOn(Confirmation.prototype, 'demander').mockReturnValue(of(false));
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    bouton(el, 'Interdire les binômes')!.click();
    fixture.detectChanges();
    expect(confirmation).toHaveBeenCalledTimes(1);
    http.expectNone('/api/regles-binome/2');
    expect(el.textContent).toContain('Autorisés');
    expect(bouton(el, 'Interdire les binômes')!.disabled).toBe(false);
  });

  it('autorise de nouveau les binômes sans confirmation', () => {
    const fixture = ouvrir({
      ...regles,
      filieres: [
        {
          ...rt,
          binomesAutorises: false,
          decideur: 'Brahim Oumar',
          dateDecision: '2026-01-20T09:00:00Z',
        },
      ],
    });
    const el = fixture.nativeElement as HTMLElement;
    bouton(el, 'Autoriser les binômes')!.click();
    const requete = http.expectOne('/api/regles-binome/2');
    expect(requete.request.body).toEqual({ binomesAutorises: true });
    requete.flush(rt);
    fixture.detectChanges();
    expect(el.textContent).toContain('Autorisés');
  });

  it("affiche l'erreur du serveur puis réessaie", () => {
    const fixture = TestBed.createComponent(ReglesBinome);
    fixture.detectChanges();
    http
      .expectOne('/api/regles-binome')
      .flush(
        { detail: "Vous n'êtes responsable d'aucune filière active." },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('aucune filière');
    bouton(el, 'Réessayer')!.click();
    http.expectOne('/api/regles-binome').flush(regles);
    fixture.detectChanges();
    expect(el.textContent).toContain('RT');
  });
});
