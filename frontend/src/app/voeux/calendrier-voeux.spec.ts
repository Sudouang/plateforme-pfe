import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CalendrierVoeux } from './calendrier-voeux';
import { CalendrierFiliere, Calendriers } from './voeux.api';
import { Confirmation } from '../commun/confirmation';
import { of } from 'rxjs';

registerLocaleData(localeFr);

const gl: CalendrierFiliere = {
  filiereId: 1,
  code: 'GL',
  nom: 'Génie logiciel',
  dateLimite: null,
  decideur: null,
  dateDecision: null,
  ouverts: false,
  groupesAvecVoeux: 0,
};

const calendriers: Calendriers = { annee: '2025-2026', finAnnee: '2026-07-31', filieres: [gl] };

function bouton(el: HTMLElement): HTMLButtonElement {
  return el.querySelector('td.boutons button') as HTMLButtonElement;
}

describe('CalendrierVoeux', () => {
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
  afterEach(() => http.verify());

  function ouvrir(c: Calendriers = calendriers) {
    const fixture = TestBed.createComponent(CalendrierVoeux);
    fixture.detectChanges();
    http.expectOne('/api/calendrier-voeux').flush(c);
    fixture.detectChanges();
    return fixture;
  }

  it('fixe la date limite d’une filière', () => {
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Pas encore ouverts');
    const champ = el.querySelector('input[type=date]') as HTMLInputElement;
    expect(champ.max).toBe('2026-07-31');
    expect(bouton(el).disabled).toBe(true);

    champ.value = '2026-03-15';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(bouton(el).disabled).toBe(false);
    bouton(el).click();
    const requete = http.expectOne('/api/calendrier-voeux/1');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ dateLimite: '2026-03-15' });
    requete.flush({
      ...gl,
      dateLimite: '2026-03-15',
      decideur: 'Brahim Oumar',
      dateDecision: '2026-01-10T08:00:00Z',
      ouverts: true,
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Ouverts');
    expect(el.textContent).toContain('par Brahim Oumar, le 10 janvier 2026');
    expect(bouton(el).disabled).toBe(true);
  });

  it('montre une filière close et le nombre de groupes ayant classé', () => {
    const el = ouvrir({
      ...calendriers,
      filieres: [{ ...gl, dateLimite: '2026-01-05', ouverts: false, groupesAvecVoeux: 12 }],
    }).nativeElement as HTMLElement;
    expect(el.textContent).toContain('Clos');
    expect(el.querySelector('tbody td:nth-of-type(3)')!.textContent).toContain('12');
  });

  it('demande confirmation avant de rouvrir des vœux clos', () => {
    const confirmation = vi
      .spyOn(Confirmation.prototype, 'demander')
      .mockReturnValueOnce(of(false))
      .mockReturnValueOnce(of(true));
    const fixture = ouvrir({
      ...calendriers,
      filieres: [{ ...gl, dateLimite: '2026-01-05', ouverts: false }],
    });
    const el = fixture.nativeElement as HTMLElement;
    const champ = el.querySelector('input[type=date]') as HTMLInputElement;
    champ.value = '2026-03-15';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    bouton(el).click();
    expect(confirmation.mock.calls[0][0].message).toContain("l'affectation déjà lancée");
    http.expectNone('/api/calendrier-voeux/1');

    bouton(el).click();
    http
      .expectOne('/api/calendrier-voeux/1')
      .flush({ ...gl, dateLimite: '2026-03-15', ouverts: true });
    confirmation.mockRestore();
  });

  it('signale le refus du serveur sans changer la ligne', () => {
    const fixture = ouvrir();
    const el = fixture.nativeElement as HTMLElement;
    const champ = el.querySelector('input[type=date]') as HTMLInputElement;
    champ.value = '2027-03-15';
    champ.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    bouton(el).click();
    http
      .expectOne('/api/calendrier-voeux/1')
      .flush(
        { detail: 'La date limite doit tomber avant la fin de l’année.' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();
    expect(el.textContent).toContain('Pas encore ouverts');
    expect(bouton(el).disabled).toBe(false);
  });

  it("affiche l'erreur de chargement puis réessaie", () => {
    const fixture = TestBed.createComponent(CalendrierVoeux);
    fixture.detectChanges();
    http
      .expectOne('/api/calendrier-voeux')
      .flush(
        { detail: 'Aucune année universitaire n’est active.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('Aucune année');
    (el.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    http.expectOne('/api/calendrier-voeux').flush(calendriers);
    fixture.detectChanges();
    expect(el.textContent).toContain('GL');
  });
});
