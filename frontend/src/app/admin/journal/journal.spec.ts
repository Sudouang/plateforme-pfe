import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AnneeLue } from '../../evaluation/resultats.api';
import { PageDuJournal } from './journal';
import { ACTIONS_JOURNAL, LigneJournal, PageJournal } from './journal.api';

registerLocaleData(localeFr);

const ACTIVE: AnneeLue = { id: 2, libelle: '2026-2027', etat: 'ACTIVE' };
const PASSEE: AnneeLue = { id: 1, libelle: '2025-2026', etat: 'ARCHIVEE' };

const ligne = (surcharge: Partial<LigneJournal> = {}): LigneJournal => ({
  id: 9,
  date: '2026-12-30T23:30:00Z',
  action: 'NOTES_MODIFIEES',
  auteur: 'Kaltouma Djibrine',
  role: 'ENSEIGNANT',
  filieres: 'RT',
  objet: 'Annuaire (Abdel Mahamat et Fatimé Ali)',
  detail: 'Notes modifiées : Rapport.',
  ...surcharge,
});

const page = (surcharge: Partial<PageJournal> = {}): PageJournal => ({
  annee: ACTIVE,
  annees: [ACTIVE, PASSEE],
  ouvertLe: '2026-12-30T09:15:00Z',
  lignes: [ligne()],
  total: 1,
  page: 0,
  taille: 50,
  ...surcharge,
});

describe('PageDuJournal', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<PageDuJournal>;
  let routeur: Router;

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
    routeur = TestBed.inject(Router);
    fixture = TestBed.createComponent(PageDuJournal);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  async function repondre(parametres: string, reponse: PageJournal): Promise<void> {
    http.expectOne(`/api/admin/journal?${parametres}`).flush(reponse);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  async function aller(queryParams: Record<string, unknown>): Promise<void> {
    await routeur.navigate([], { queryParams });
    fixture.detectChanges();
  }

  const texte = (selecteur: string) =>
    (fixture.nativeElement as HTMLElement)
      .querySelector(selecteur)
      ?.textContent?.replace(/\s+/g, ' ')
      .trim();

  const nav = () =>
    Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('nav > *')).map((e) =>
      e.textContent?.trim(),
    );

  const composant = () =>
    fixture.componentInstance as unknown as {
      choisirAnnee(id: number): void;
      choisirAction(a: string | null): void;
    };

  it("montre l'action, l'objet, l'auteur et son rôle, à l'heure du Tchad", async () => {
    await repondre('page=0', page());
    // 23 h 30 en temps universel : déjà le lendemain à N'Djamena.
    expect(texte('time')).toBe('31/12/2026 00:30');
    expect(texte('.action strong')).toBe("Notes d'un juré enregistrées");
    expect(texte('.action .code')).toBe('RT');
    expect(texte('.action p')).toBe('Annuaire (Abdel Mahamat et Fatimé Ali)');
    expect(texte('.action .detail')).toBe('Notes modifiées : Rapport.');
    expect(texte('.auteur')).toBe('Par Kaltouma Djibrine Enseignant');
    expect(texte('[data-debut]')).toContain('Le journal commence le 30 décembre 2026 à 10:15.');
    expect(texte('.decompte')).toBe('1 action');
    expect(texte('nav')).toBeUndefined();
  });

  it('dit clairement pourquoi la liste est vide', async () => {
    await repondre('page=0', page({ lignes: [], total: 0 }));
    expect(texte('app-etat-vide')).toContain(
      "Aucune action dans le journal de l'année 2026-2027 pour l'instant.",
    );
    await aller({ action: 'SUJET_REFUSE' });
    await repondre('page=0&action=SUJET_REFUSE', page({ lignes: [], total: 0 }));
    expect(texte('app-etat-vide')).toContain('Aucune action de ce type');
    await aller({ page: 7 });
    await repondre('page=6', page({ lignes: [], total: 60 }));
    expect(texte('app-etat-vide')).toContain("Cette page n'existe pas.");
    expect(texte('.decompte')).toBe('60 actions');
    await aller({});
    await repondre('page=0', page({ annee: null, lignes: [], total: 0, annees: [PASSEE] }));
    expect(texte('app-etat-vide')).toContain('Choisissez une année pour lire son journal.');
  });

  it("garde les filtres et la page dans l'adresse", async () => {
    await repondre('page=0', page({ total: 120 }));
    expect(texte('.decompte')).toBe('120 actions, page 1 sur 3');
    expect(nav()).toEqual(['Page 1 sur 3', 'Actions plus anciennes']);
    (fixture.nativeElement as HTMLElement).querySelector<HTMLAnchorElement>('nav a')!.click();
    await fixture.whenStable();
    expect(routeur.url).toBe('/?page=2');
    await repondre('page=1', page({ total: 120, page: 1 }));
    expect(nav()).toEqual(['Actions plus récentes', 'Page 2 sur 3', 'Actions plus anciennes']);
    // Le lien activé a disparu : le focus est au début de la nouvelle liste.
    expect(document.activeElement).toBe(
      (fixture.nativeElement as HTMLElement).querySelector('#liste'),
    );

    // Changer un filtre revient à la première page.
    composant().choisirAction('SUJET_VALIDE');
    await fixture.whenStable();
    expect(routeur.url).toBe('/?action=SUJET_VALIDE');
    await repondre('page=0&action=SUJET_VALIDE', page());
    composant().choisirAnnee(1);
    await fixture.whenStable();
    expect(routeur.url).toBe('/?action=SUJET_VALIDE&annee=1');
    await repondre('page=0&anneeId=1&action=SUJET_VALIDE', page({ annee: PASSEE }));
    // L'année active ne s'écrit pas dans l'adresse.
    composant().choisirAnnee(2);
    await fixture.whenStable();
    expect(routeur.url).toBe('/?action=SUJET_VALIDE');
    await repondre('page=0&action=SUJET_VALIDE', page());
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.effacer')!.click();
    await fixture.whenStable();
    expect(routeur.url).toBe('/');
    await repondre('page=0', page());
  });

  it("ignore une adresse invalide et n'affiche que la dernière demande", async () => {
    const premiere = http.expectOne('/api/admin/journal?page=0');
    await aller({ annee: 'abc', action: 'toString', page: '-2' });
    // Les mêmes critères : pas de seconde lecture.
    http.expectNone('/api/admin/journal?page=0');
    await aller({ annee: 1 });
    expect(premiere.cancelled).toBe(true);
    await repondre('page=0&anneeId=1', page({ annee: PASSEE }));
    expect(texte('time')).toBeDefined();
  });

  it("explique une erreur et propose de revenir à l'année active", async () => {
    await aller({ annee: 99 });
    http.match('/api/admin/journal?page=0').forEach((r) => expect(r.cancelled).toBe(true));
    http
      .expectOne('/api/admin/journal?page=0&anneeId=99')
      .flush(
        { detail: 'Année universitaire introuvable.' },
        { status: 404, statusText: 'Not Found' },
      );
    fixture.detectChanges();
    expect(texte('[role=alert]')).toContain('Année universitaire introuvable.');
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.retour')!.click();
    await fixture.whenStable();
    await repondre('page=0', page());
    expect(texte('[role=alert]')).toBeUndefined();
  });
});

describe('ACTIONS_JOURNAL', () => {
  it('nomme toutes les actions du serveur', () => {
    expect(ACTIONS_JOURNAL.flatMap((g) => g.actions)).toHaveLength(20);
  });
});
