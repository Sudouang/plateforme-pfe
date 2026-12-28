import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { INTERVALLE_SUIVI_MS } from './convocations';
import { AvisRetrait, RetraitVue, Retraits as RetraitsVue } from './planning.api';
import { Retraits } from './retraits';

registerLocaleData(localeFr);

const URL = '/api/plannings/retraits?filiereId=2';

function retrait(avis: Partial<AvisRetrait> | null, partiel: Partial<RetraitVue> = {}): RetraitVue {
  return {
    id: 4,
    publiePar: 'Brahim Oumar',
    publieLe: '2026-12-27T10:15:00Z',
    retirePar: 'Fictif Admin',
    retireLe: '2026-12-28T09:30:00Z',
    motif: 'Président du jury malade le jour prévu',
    avis:
      avis === null
        ? null
        : {
            enCours: false,
            interrompu: false,
            acceptees: 9,
            echecs: 0,
            aEnvoyer: 0,
            nonPrevenus: 0,
            nomsNonPrevenus: [],
            reprisePossible: false,
            sansReprise: null,
            ...avis,
          },
    ...partiel,
  };
}

const vue = (...retraits: RetraitVue[]): RetraitsVue => ({ filiereId: 2, retraits });

describe('Retraits', () => {
  let http: HttpTestingController;
  let annonces: string[];

  async function creer(initial: RetraitsVue) {
    annonces = [];
    TestBed.configureTestingModule({
      imports: [Retraits],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: LiveAnnouncer, useValue: { announce: (t: string) => annonces.push(t) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Retraits);
    fixture.componentRef.setInput('filiereId', 2);
    fixture.componentRef.setInput('cle', 6);
    fixture.detectChanges();
    http.expectOne(URL).flush(initial);
    fixture.detectChanges();
    await fixture.whenStable();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  const texte = (e: Element) => e.textContent!.replace(/\s+/g, ' ').trim();

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  it('dit qui avait publié, qui a retiré, pourquoi, et l’état de l’avis sans parler de « reçu »', async () => {
    const { el } = await creer(vue(retrait({ nonPrevenus: 1, nomsNonPrevenus: ['Ali Mahamat'] })));
    expect(texte(el.querySelector('h3')!)).toBe('Publication retirée');
    const ligne = texte(el.querySelector('li')!);
    expect(ligne).toMatch(
      /^Publié le 27 décembre 2026 à \d\d:15 par Brahim Oumar, retiré le 28 décembre 2026 à \d\d:30 par Fictif Admin\./,
    );
    expect(texte(el.querySelector('.motif')!)).toBe(
      'Motif (interne) : Président du jury malade le jour prévu',
    );
    expect(texte(el.querySelector('[role="status"]')!)).toBe(
      'check_circleAvis de retrait : 9 messages acceptés par le serveur de messagerie, 1 non prévenu.',
    );
    expect(ligne).toContain('Non prévenu, compte désactivé : Ali Mahamat.');
    expect(ligne).not.toContain('reçu');
    expect(el.querySelector('button[data-reprendre-avis]')).toBeNull();
  });

  it('n’affiche rien sans retrait, et dit quand personne n’avait été convoqué', async () => {
    const { el } = await creer(vue());
    expect(el.querySelector('.retraits')).toBeNull();
    TestBed.resetTestingModule();
    const autre = await creer(vue(retrait(null), retrait({}, { id: 3 })));
    expect(texte(autre.el.querySelector('h3')!)).toBe('Publications retirées');
    expect(texte(autre.el.querySelector('li')!)).toContain(
      "Aucune convocation n'avait été envoyée : personne n'a été prévenu.",
    );
  });

  it('reprend l’envoi de l’avis, suit l’envoi puis annonce sa fin', async () => {
    const { fixture, el } = await creer(
      vue(retrait({ acceptees: 8, echecs: 1, reprisePossible: true })),
    );
    expect(texte(el.querySelector('[role="status"]')!)).toBe(
      'warningAvis de retrait : 8 messages acceptés par le serveur de messagerie, 1 échec.',
    );
    const bouton = el.querySelector<HTMLButtonElement>('button[data-reprendre-avis="4"]')!;
    expect(texte(bouton)).toBe("forward_to_inbox Reprendre l'envoi de l'avis");

    vi.useFakeTimers();
    bouton.click();
    bouton.click();
    const reprise = http.expectOne({ method: 'POST', url: '/api/plannings/retraits/4/reprise' });
    reprise.flush(vue(retrait({ acceptees: 8, aEnvoyer: 1, enCours: true })));
    fixture.detectChanges();
    expect(annonces).toContain('Reprise de l’envoi de l’avis de retrait lancée.');
    expect(texte(el.querySelector('[role="status"]')!)).toContain('1 à envoyer. Envoi en cours…');

    vi.advanceTimersByTime(INTERVALLE_SUIVI_MS);
    http.expectOne(URL).flush(vue(retrait({})));
    fixture.detectChanges();
    expect(annonces).toContain(
      'Envoi de l’avis de retrait terminé : 9 messages acceptés par le serveur de messagerie.',
    );
    vi.advanceTimersByTime(INTERVALLE_SUIVI_MS * 3);
    http.expectNone(URL);
  });

  it('montre le refus de la reprise et relit l’historique', async () => {
    const { fixture, el } = await creer(vue(retrait({ echecs: 1, reprisePossible: true })));
    el.querySelector<HTMLButtonElement>('button[data-reprendre-avis="4"]')!.click();
    const refus =
      'Le planning de RT a été publié à nouveau depuis : l’avis de retrait ne se reprend plus.';
    http
      .expectOne({ method: 'POST', url: '/api/plannings/retraits/4/reprise' })
      .flush({ detail: refus }, { status: 409, statusText: 'Conflict' });
    http.expectOne(URL).flush(vue(retrait({ echecs: 1, sansReprise: refus })));
    fixture.detectChanges();
    expect(texte(el.querySelector('[role="alert"]')!)).toBe(refus);
    expect(el.querySelector('button[data-reprendre-avis]')).toBeNull();
    // Sans reprise possible, la raison reste écrite sous l'avis.
    expect(texte(el.querySelector('li .aide')!)).toBe(refus);
  });

  it('relit l’historique quand la version du planning change', async () => {
    const { fixture, el } = await creer(vue(retrait({})));
    fixture.componentRef.setInput('cle', 7);
    fixture.detectChanges();
    http.expectOne(URL).flush(vue(retrait({}), retrait({}, { id: 5 })));
    fixture.detectChanges();
    expect(el.querySelectorAll('li[data-retrait]')).toHaveLength(2);
  });
});
