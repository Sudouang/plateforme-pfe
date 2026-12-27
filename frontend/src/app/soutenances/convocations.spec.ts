import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { of, Subject } from 'rxjs';
import { Confirmation, DemandeConfirmation } from '../commun/confirmation';
import { Convocations, INTERVALLE_SUIVI_MS } from './convocations';
import { EnvoiConvocations, EtatConvocations } from './planning.api';

registerLocaleData(localeFr);

const URL = '/api/plannings/50/convocations';

function etat(envoi: Partial<EnvoiConvocations> | null): EtatConvocations {
  return {
    planningId: 50,
    version: 7,
    apercu: { jures: 5, etudiants: 3, externes: 1, avis: 1, nonConvoques: ['Mariam Moussa'] },
    envoi:
      envoi === null
        ? null
        : {
            auteur: 'Brahim Oumar',
            date: '2026-06-01T10:15:00Z',
            enCours: false,
            interrompu: false,
            acceptees: 10,
            echecs: 0,
            aEnvoyer: 0,
            nonConvoques: 0,
            nomsNonConvoques: [],
            ...envoi,
          },
  };
}

describe('Convocations', () => {
  let http: HttpTestingController;
  let demandes: DemandeConfirmation[];
  let reponse: Subject<boolean>;
  let annonces: string[];

  async function creer(initial: EtatConvocations) {
    demandes = [];
    annonces = [];
    reponse = new Subject<boolean>();
    TestBed.configureTestingModule({
      imports: [Convocations],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        {
          provide: Confirmation,
          useValue: {
            demander: (d: DemandeConfirmation) => {
              demandes.push(d);
              return reponse;
            },
          },
        },
        { provide: LiveAnnouncer, useValue: { announce: (t: string) => annonces.push(t) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Convocations);
    fixture.componentRef.setInput('planningId', 50);
    fixture.componentRef.setInput('code', 'RT');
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

  it('annonce les convocations non envoyées et compte les destinataires avant d’envoyer', async () => {
    const { fixture, el } = await creer(etat(null));
    expect(texte(el)).toContain('Convocations non envoyées.');
    const bouton = el.querySelector<HTMLButtonElement>('button[data-convoquer="50"]')!;
    expect(bouton.getAttribute('aria-label')).toBe('Envoyer les convocations de RT');

    bouton.click();
    bouton.click();
    fixture.detectChanges();
    // Un double clic n'ouvre qu'une confirmation.
    expect(demandes).toHaveLength(1);
    expect(demandes[0].titre).toBe('Envoyer les convocations – RT');
    expect(demandes[0].action).toBe('Envoyer');
    expect(demandes[0].message).toBe(
      [
        'Un e-mail et une notification partent vers :',
        '– 5 membres de jury ;',
        '– 3 étudiants ;',
        '– 1 encadrant externe invité ;',
        "– 1 étudiant d'une soutenance non placée, prévenu qu'elle n'est pas encore planifiée.",
        'Compte désactivé, non convoqué : Mariam Moussa.',
        'Chaque personne reçoit un seul e-mail. Règle provisoire, à confirmer par l’établissement.',
      ].join('\n'),
    );
    expect(bouton.disabled || bouton.getAttribute('aria-disabled') === 'true').toBe(true);

    vi.useFakeTimers();
    reponse.next(true);
    const envoi = http.expectOne({ method: 'POST', url: URL });
    expect(envoi.request.body).toEqual({ version: 7 });
    envoi.flush(etat({ enCours: true, acceptees: 0, aEnvoyer: 10 }));
    fixture.detectChanges();
    expect(texte(el)).toContain('Convocations envoyées le 1 juin 2026 à ');
    expect(texte(el)).toContain(
      'par Brahim Oumar : 0 message accepté par le serveur de messagerie, 10 à envoyer. Envoi en cours…',
    );
    expect(annonces).toContain('Envoi des convocations lancé.');
    expect(el.querySelector('[role="status"]')).not.toBeNull();

    // L'état est relu tant que l'envoi tourne, puis la fin est annoncée.
    vi.advanceTimersByTime(INTERVALLE_SUIVI_MS);
    http.expectOne(URL).flush(etat({}));
    fixture.detectChanges();
    expect(texte(el)).toContain('10 messages acceptés par le serveur de messagerie.');
    expect(texte(el)).not.toContain('reçu');
    expect(annonces).toContain(
      'Envoi terminé : 10 messages acceptés par le serveur de messagerie.',
    );
    expect(el.querySelector('button[data-reprendre]')).toBeNull();
    vi.advanceTimersByTime(INTERVALLE_SUIVI_MS * 3);
    http.expectNone(URL);
  });

  it('n’envoie rien si l’utilisateur annule', async () => {
    const { fixture, el } = await creer(etat(null));
    el.querySelector<HTMLButtonElement>('button[data-convoquer]')!.click();
    reponse.next(false);
    fixture.detectChanges();
    http.expectNone({ method: 'POST', url: URL });
    expect(el.querySelector<HTMLButtonElement>('button[data-convoquer]')!.disabled).toBe(false);
  });

  it('signale les échecs et les non convoqués, puis reprend l’envoi', async () => {
    const { fixture, el } = await creer(
      etat({ acceptees: 8, echecs: 1, nonConvoques: 1, nomsNonConvoques: ['Mariam Moussa'] }),
    );
    expect(texte(el)).toContain(
      '8 messages acceptés par le serveur de messagerie, 1 échec, 1 non convoqué.',
    );
    expect(texte(el)).toContain(
      'Non convoqué, compte désactivé : Mariam Moussa. Un compte réactivé reçoit sa convocation avec « Reprendre l’envoi ».',
    );
    expect(el.querySelector('mat-icon')!.textContent).toContain('warning');

    el.querySelector<HTMLButtonElement>('button[data-reprendre="50"]')!.click();
    http.expectOne({ method: 'POST', url: `${URL}/reprise` }).flush(etat({ acceptees: 10 }));
    fixture.detectChanges();
    expect(annonces).toContain('Reprise de l’envoi des convocations lancée.');
    expect(el.querySelector('button[data-reprendre]')).toBeNull();
  });

  it('accorde la phrase des non convoqués au pluriel', async () => {
    const { el } = await creer(
      etat({ acceptees: 8, nonConvoques: 2, nomsNonConvoques: ['Mariam Moussa', 'Ali Mahamat'] }),
    );
    expect(texte(el)).toContain(
      '8 messages acceptés par le serveur de messagerie, 2 non convoqués. Non convoqués, comptes désactivés : Mariam Moussa, Ali Mahamat.',
    );
  });

  it('propose de reprendre un envoi interrompu par un redémarrage', async () => {
    const { el } = await creer(etat({ interrompu: true, acceptees: 4, aEnvoyer: 6 }));
    expect(texte(el)).toContain(
      "4 messages acceptés par le serveur de messagerie, 6 à envoyer. L'envoi a été interrompu (redémarrage du serveur) : reprenez-le.",
    );
    expect(el.querySelector('button[data-reprendre]')).not.toBeNull();
  });

  it('affiche le refus du serveur et relit l’état', async () => {
    const { fixture, el } = await creer(etat({ echecs: 2, acceptees: 8 }));
    el.querySelector<HTMLButtonElement>('button[data-reprendre]')!.click();
    http
      .expectOne({ method: 'POST', url: `${URL}/reprise` })
      .flush(
        { detail: "L'envoi des convocations est encore en cours : attendez qu'il se termine." },
        { status: 409, statusText: 'Conflict' },
      );
    http.expectOne(URL).flush(etat({ enCours: true, echecs: 2, acceptees: 8 }));
    fixture.detectChanges();
    expect(texte(el.querySelector('[role="alert"]')!)).toBe(
      "L'envoi des convocations est encore en cours : attendez qu'il se termine.",
    );
    expect(texte(el)).toContain('Envoi en cours…');
  });

  it('montre une erreur si l’état ne se lit pas', async () => {
    TestBed.configureTestingModule({
      imports: [Convocations],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Confirmation, useValue: { demander: () => of(false) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Convocations);
    fixture.componentRef.setInput('planningId', 50);
    fixture.componentRef.setInput('code', 'RT');
    fixture.detectChanges();
    http
      .expectOne(URL)
      .flush({ detail: 'Ce planning n’existe plus.' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(texte(fixture.nativeElement).trim()).toBe('Ce planning n’existe plus.');
  });
});
