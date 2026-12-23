import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Disponibilites, resumer } from './disponibilites';
import { MesDisponibilites } from './disponibilites.api';

registerLocaleData(localeFr);

const URL = '/api/soutenances/disponibilites';

const grille = (surcharge: Partial<MesDisponibilites> = {}): MesDisponibilites => ({
  annee: '2025-2026',
  facultatif: false,
  pasMinutes: 30,
  jours: [
    {
      date: '2026-06-15',
      cases: ['08:00:00', '08:30:00', '09:00:00', '13:00:00'],
      cochees: ['08:00:00', '08:30:00'],
    },
    { date: '2026-06-16', cases: ['08:00:00', '08:30:00'], cochees: [] },
  ],
  plagesIgnorees: 0,
  ...surcharge,
});

describe('resumer', () => {
  it('réunit les demi-heures qui se suivent en plages', () => {
    const cases = ['08:00:00', '08:30:00', '09:00:00', '13:00:00', '13:30:00'];
    expect(resumer(cases, new Set(['08:00:00', '08:30:00', '13:30:00']), 30)).toBe(
      '08:00 – 09:00, 13:30 – 14:00',
    );
    expect(resumer(cases, new Set(), 30)).toBe('');
  });

  it('sépare deux demi-heures cochées quand une case manque entre elles', () => {
    // 11:30 puis 13:00 : la pause de midi n'est pas dans la grille.
    expect(resumer(['11:30:00', '13:00:00'], new Set(['11:30:00', '13:00:00']), 30)).toBe(
      '11:30 – 12:00, 13:00 – 13:30',
    );
  });
});

describe('Disponibilites', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Disponibilites>;

  function ouvrir(v: MesDisponibilites): HTMLElement {
    TestBed.configureTestingModule({
      imports: [Disponibilites],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Disponibilites);
    fixture.detectChanges();
    http.expectOne(URL).flush(v);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const cases = (el: HTMLElement, jour = 0) =>
    Array.from(
      el.querySelectorAll('section.jour')[jour].querySelectorAll<HTMLButtonElement>('button.case'),
    );
  const bouton = (el: HTMLElement, texte: string) =>
    Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes(texte),
    )!;

  afterEach(() => http.verify());

  it('affiche un jour par carte, ses demi-heures et ce qui est coché, en texte et par aria-pressed', () => {
    const el = ouvrir(grille());

    expect(el.querySelectorAll('section.jour').length).toBe(2);
    expect(el.querySelector('h2')?.textContent).toContain('lundi 15 juin 2026');
    const lundi = cases(el);
    expect(lundi.map((b) => b.textContent?.trim())).toEqual([
      'check 08:00',
      'check 08:30',
      '09:00',
      '13:00',
    ]);
    expect(lundi.map((b) => b.getAttribute('aria-pressed'))).toEqual([
      'true',
      'true',
      'false',
      'false',
    ]);
    expect(lundi[0].getAttribute('aria-label')).toBe('08:00 – 08:30');
    expect(el.querySelector('.resume')?.textContent).toContain('Disponible : 08:00 – 09:00');
    expect(el.querySelectorAll('.resume')[1].textContent).toContain(
      'Aucune disponibilité ce jour.',
    );
    expect(el.textContent).toContain('Sans réponse, vous êtes considéré comme indisponible.');
    expect(el.textContent).not.toContain('Saisie facultative');
  });

  it('bascule une case au clic et n’autorise l’enregistrement qu’après une modification', () => {
    const el = ouvrir(grille());
    const enregistrer = bouton(el, 'Enregistrer');
    expect(enregistrer.disabled).toBe(true);

    cases(el)[2].click();
    cases(el)[0].click();
    fixture.detectChanges();

    expect(cases(el)[2].getAttribute('aria-pressed')).toBe('true');
    expect(cases(el)[0].getAttribute('aria-pressed')).toBe('false');
    expect(el.querySelector('.resume')?.textContent).toContain('08:30 – 09:30');
    expect(el.textContent).toContain('modifications non enregistrées');
    expect(enregistrer.disabled).toBe(false);
  });

  it('coche ou décoche toute une journée', () => {
    const el = ouvrir(grille());

    bouton(el, 'Tout cocher').click();
    fixture.detectChanges();
    expect(cases(el).every((b) => b.getAttribute('aria-pressed') === 'true')).toBe(true);
    expect(el.textContent).toContain('4 demi-heures cochées');

    bouton(el, 'Tout décocher').click();
    fixture.detectChanges();
    expect(cases(el).some((b) => b.getAttribute('aria-pressed') === 'true')).toBe(false);
    expect(el.textContent).toContain('0 demi-heure cochée');
  });

  it('envoie toutes les cases cochées et reprend la réponse du serveur', () => {
    const el = ouvrir(grille());
    cases(el, 1)[1].click();
    fixture.detectChanges();

    bouton(el, 'Enregistrer').click();
    const requete = http.expectOne(URL);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      cases: [
        { date: '2026-06-15', debut: '08:00' },
        { date: '2026-06-15', debut: '08:30' },
        { date: '2026-06-16', debut: '08:30' },
      ],
    });
    requete.flush(grille());
    fixture.detectChanges();

    expect(el.textContent).not.toContain('modifications non enregistrées');
    expect(cases(el, 1)[1].getAttribute('aria-pressed')).toBe('false');
  });

  it('affiche le refus du serveur sans perdre la saisie', () => {
    const el = ouvrir(grille());
    cases(el)[3].click();
    fixture.detectChanges();

    bouton(el, 'Enregistrer').click();
    http
      .expectOne(URL)
      .flush(
        { detail: "Le créneau du 15/06/2026 à 13:00 n'est pas proposé : rechargez la page." },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    expect(el.querySelector('[role=alert]')?.textContent).toContain("n'est pas proposé");
    expect(cases(el)[3].getAttribute('aria-pressed')).toBe('true');
  });

  it('dit à l’encadrant externe que la saisie est facultative', () => {
    const el = ouvrir(grille({ facultatif: true }));

    expect(el.querySelector('.info')?.textContent).toContain('Saisie facultative.');
  });

  it('signale les plages conservées mais sans effet après un changement de période', () => {
    const el = ouvrir(grille({ plagesIgnorees: 2 }));

    expect(el.textContent).toContain('2 plages saisies plus tôt ne correspondent plus');
    expect(el.textContent).toContain('conservées, mais sans effet');
  });

  it('explique qu’il n’y a rien à saisir tant qu’aucune période n’est définie', () => {
    const el = ouvrir(grille({ jours: [] }));

    expect(el.textContent).toContain("Aucune période de soutenances n'est encore définie.");
    expect(el.textContent).not.toContain('Enregistrer');
  });
});
