import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { ReunionDialog } from './reunion-dialog';
import { aDesRetards, Reunions, resteAFaire } from './reunions';
import { MesReunions, ReunionVue } from './reunions.api';
import { Confirmation } from '../commun/confirmation';

registerLocaleData(localeFr);

const ancienne: ReunionVue = {
  id: 1,
  date: '2026-11-20',
  resume: 'Lancement du projet.',
  creePar: 'Hawa Ahmat',
  creeLe: '2026-11-20T15:00:00Z',
  modifieLe: null,
  taches: [],
};

const recente: ReunionVue = {
  id: 2,
  date: '2026-12-10',
  resume: 'Plan du rapport validé.\nReste la conception.',
  creePar: 'Hawa Ahmat',
  creeLe: '2026-12-10T15:00:00Z',
  modifieLe: '2026-12-11T08:00:00Z',
  taches: [
    {
      id: 11,
      libelle: 'Corriger le diagramme de classes',
      echeance: '2026-12-12',
      faite: false,
      faitePar: null,
      faiteLe: null,
      enRetard: true,
    },
    {
      id: 12,
      libelle: 'Installer le banc de test',
      echeance: null,
      faite: true,
      faitePar: 'Ali Haggar',
      faiteLe: '2026-12-11T10:00:00Z',
      enRetard: false,
    },
    {
      id: 13,
      libelle: 'Préparer la démonstration',
      echeance: '2027-01-15',
      faite: false,
      faitePar: null,
      faiteLe: null,
      enRetard: false,
    },
  ],
};

const suivi: MesReunions = {
  annee: '2026-2027',
  debutAnnee: '2026-10-01',
  finAnnee: '2027-07-31',
  projets: [
    {
      id: 5,
      titre: "Supervision d'un réseau",
      filiere: 'RT',
      etudiants: 'Ali Haggar et Fatimé Ahmat',
      encadrant: 'Hawa Ahmat',
      reunions: [recente, ancienne],
    },
  ],
};

describe('Reunions', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Reunions>;

  function ouvrir(role: string, s: MesReunions = suivi): HTMLElement {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: AuthService, useValue: { utilisateur: signal({ role }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Reunions);
    fixture.detectChanges();
    http.expectOne('/api/reunions').flush(s);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  function reunions(el: HTMLElement): HTMLElement[] {
    return Array.from(el.querySelectorAll<HTMLElement>('article.reunion'));
  }

  it('montre à l’étudiant les comptes rendus, la plus récente d’abord', () => {
    const el = ouvrir('ETUDIANT');
    expect(el.textContent).toContain('Cochez une tâche quand elle est faite');
    expect(el.textContent).toContain('Ali Haggar et Fatimé Ahmat – encadré par Hawa Ahmat');
    // US-68 : le reste à faire en étiquette « danger » puisqu'une tâche est en retard.
    const reste = el.querySelector('app-etiquette.reste')!;
    expect(reste.textContent).toContain('2 tâches à faire, dont 1 en retard');
    expect(reste.getAttribute('data-etat')).toBe('danger');
    const [premiere, seconde] = reunions(el);
    expect(premiere.querySelector('h3')?.textContent).toBe('Réunion du 10 décembre 2026');
    expect(premiere.textContent).toContain('corrigée le 11 décembre 2026');
    expect(premiere.querySelector('.resume')?.textContent).toBe(
      'Plan du rapport validé.\nReste la conception.',
    );
    const taches = premiere.querySelectorAll('ul.taches > li');
    expect(taches.length).toBe(3);
    expect(taches[0].textContent).toContain('pour le 12 décembre 2026');
    expect(taches[0].querySelector('app-etiquette[data-etat="danger"]')?.textContent).toContain(
      'En retard',
    );
    expect(taches[1].classList).toContain('faite');
    expect(taches[1].textContent).toContain('faite par Ali Haggar le 11 décembre');
    expect(taches[2].querySelector('app-etiquette[data-etat="danger"]')).toBeNull();
    expect(seconde.textContent).toContain('Aucune tâche fixée.');
    expect(el.querySelector('button.consigner')).toBeNull();
    expect(el.querySelector('button.modifier')).toBeNull();
    expect(el.querySelector('button.supprimer')).toBeNull();
  });

  it('coche une tâche faite', () => {
    const el = ouvrir('ETUDIANT');
    const caseACocher = reunions(el)[0].querySelector(
      'li input[type=checkbox]',
    ) as HTMLInputElement;
    caseACocher.click();
    const requete = http.expectOne('/api/reunions/taches/11');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ faite: true });
    requete.flush({
      ...recente.taches[0],
      faite: true,
      faitePar: 'Fatimé Ahmat',
      faiteLe: '2026-12-17T09:00:00Z',
      enRetard: false,
    });
    fixture.detectChanges();
    const ligne = reunions(el)[0].querySelector('ul.taches > li') as HTMLElement;
    expect(ligne.classList).toContain('faite');
    expect(ligne.textContent).toContain('faite par Fatimé Ahmat le 17 décembre');
    expect(ligne.querySelector('app-etiquette[data-etat="danger"]')).toBeNull();
    expect(el.querySelector('.reste')?.textContent).toContain('1 tâche à faire');
    expect(el.querySelector('.reste')?.getAttribute('data-etat')).toBe('attention');
  });

  it('remet la case dans son état si le serveur refuse', () => {
    const el = ouvrir('ETUDIANT');
    const caseACocher = reunions(el)[0].querySelector(
      'li input[type=checkbox]',
    ) as HTMLInputElement;
    caseACocher.click();
    fixture.detectChanges();
    expect(caseACocher.disabled).toBe(true);
    http
      .expectOne('/api/reunions/taches/11')
      .flush(
        { detail: 'Ce projet appartient à une année universitaire close.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(caseACocher.checked).toBe(false);
    expect(caseACocher.disabled).toBe(false);
  });

  it('laisse l’encadrant consigner une réunion', () => {
    const el = ouvrir('ENSEIGNANT');
    expect(el.textContent).toContain('Consignez chaque réunion tenue avec un groupe');
    const nouvelle: ReunionVue = { ...ancienne, id: 3, date: '2026-12-16', resume: 'Point.' };
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(nouvelle) } as never);

    (el.querySelector('button.consigner') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(dialogue.open).toHaveBeenCalledWith(ReunionDialog, {
      width: '680px',
      maxWidth: '95vw',
      data: {
        projetId: 5,
        projet: "Supervision d'un réseau",
        debutAnnee: '2026-10-01',
        finAnnee: '2027-07-31',
        reunion: undefined,
      },
    });
    expect(reunions(el).map((r) => r.querySelector('h3')?.textContent)).toEqual([
      'Réunion du 16 décembre 2026',
      'Réunion du 10 décembre 2026',
      'Réunion du 20 novembre 2026',
    ]);
  });

  it('laisse l’encadrant corriger un compte rendu', () => {
    const el = ouvrir('ENSEIGNANT');
    const corrigee: ReunionVue = {
      ...ancienne,
      resume: 'Lancement du projet, cahier des charges.',
    };
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(corrigee) } as never);
    const bouton = reunions(el)[1].querySelector('button.modifier') as HTMLButtonElement;
    expect(bouton.getAttribute('aria-label')).toBe('Corriger la réunion du 20 novembre 2026');

    bouton.click();
    fixture.detectChanges();

    const options = vi.mocked(dialogue.open).mock.calls[0][1] as { data: { reunion?: ReunionVue } };
    expect(options.data.reunion).toBe(ancienne);
    expect(reunions(el).length).toBe(2);
    expect(reunions(el)[1].querySelector('.resume')?.textContent).toBe(
      'Lancement du projet, cahier des charges.',
    );
  });

  it('ne change rien si l’encadrant ferme le dialogue sans enregistrer', () => {
    const el = ouvrir('ENSEIGNANT');
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(undefined) } as never);
    (el.querySelector('button.consigner') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(reunions(el).length).toBe(2);
  });

  it('supprime un compte rendu après confirmation', () => {
    const el = ouvrir('ENSEIGNANT');
    const confirmation = vi
      .spyOn(Confirmation.prototype, 'demander')
      .mockReturnValueOnce(of(false));
    const bouton = reunions(el)[0].querySelector('button.supprimer') as HTMLButtonElement;
    bouton.click();
    expect(confirmation).toHaveBeenCalledWith({
      titre: 'Supprimer le compte rendu',
      message: 'Supprimer le compte rendu de la réunion du 10 décembre 2026 et ses 3 tâches ?',
      action: 'Supprimer',
      danger: true,
    });
    http.expectNone('/api/reunions/2');

    confirmation.mockReturnValueOnce(of(true));
    bouton.click();
    const requete = http.expectOne('/api/reunions/2');
    expect(requete.request.method).toBe('DELETE');
    requete.flush(null);
    fixture.detectChanges();
    expect(reunions(el).length).toBe(1);
    expect(el.querySelector('.reste')).toBeNull();
    confirmation.mockRestore();
  });

  it('dit à l’étudiant sans sujet qu’il n’a pas encore de réunion', () => {
    const el = ouvrir('ETUDIANT', { ...suivi, projets: [] });
    expect(el.textContent).toContain('Vos réunions apparaîtront ici une fois votre sujet affecté.');
  });

  it('dit à l’encadrant qu’il n’encadre aucun projet', () => {
    const el = ouvrir('ENCADRANT_EXTERNE', { ...suivi, projets: [] });
    expect(el.textContent).toContain("Vous n'encadrez aucun projet cette année.");
  });

  it('dit quand un projet n’a pas encore de réunion', () => {
    const el = ouvrir('ENSEIGNANT', {
      ...suivi,
      projets: [{ ...suivi.projets[0], reunions: [] }],
    });
    expect(el.textContent).toContain('Aucune réunion consignée pour ce projet.');
  });
});

describe('resteAFaire', () => {
  it('repère un projet dont une tâche est en retard, d’après le serveur (US-68)', () => {
    const p = suivi.projets[0];
    expect(aDesRetards(p)).toBe(true);
    const sansRetard = {
      ...p,
      reunions: p.reunions.map((r) => ({
        ...r,
        taches: r.taches.map((t) => ({ ...t, enRetard: false })),
      })),
    };
    expect(aDesRetards(sansRetard)).toBe(false);
  });

  it('compte les tâches ouvertes et celles en retard', () => {
    const p = suivi.projets[0];
    expect(resteAFaire(p)).toBe('2 tâches à faire, dont 1 en retard');
    expect(resteAFaire({ ...p, reunions: [ancienne] })).toBeNull();
    const une = { ...recente, taches: [recente.taches[2]] };
    expect(resteAFaire({ ...p, reunions: [une] })).toBe('1 tâche à faire');
  });
});
