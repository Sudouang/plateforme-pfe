import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { LiveAnnouncer } from '@angular/cdk/a11y';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { Voeux } from './voeux';
import { MesVoeux, SujetVoeu } from './voeux.api';

registerLocaleData(localeFr);

function sujet(id: number, titre: string): SujetVoeu {
  return {
    id,
    titre,
    domaine: 'Génie logiciel',
    nbEtudiants: 1,
    encadrant: 'Hawa Ahmat',
    entreprise: null,
  };
}

const a = sujet(1, 'Application de stock');
const b = sujet(2, 'Bibliothèque numérique');
const c = sujet(3, 'Chatbot d’orientation');
const d = sujet(4, 'Dossier médical');
const e = sujet(5, 'Emploi du temps');
const f = sujet(6, 'Forum des anciens');

const ouverts: MesVoeux = {
  annee: '2025-2026',
  filiere: 'GL',
  dateLimite: '2026-03-15',
  ouverts: true,
  taille: 1,
  camarade: null,
  version: null,
  voeux: [],
  modifiePar: null,
  modifieLe: null,
  proposables: [a, b, c, d, e, f],
  sujetAffecte: null,
};

function bouton(el: HTMLElement, libelle: string): HTMLButtonElement | undefined {
  return [...el.querySelectorAll('button')].find(
    (x) => x.textContent!.includes(libelle) || x.getAttribute('aria-label') === libelle,
  );
}

describe('Voeux', () => {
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

  function ouvrir(etat: MesVoeux) {
    const fixture = TestBed.createComponent(Voeux);
    fixture.detectChanges();
    http.expectOne('/api/voeux').flush(etat);
    fixture.detectChanges();
    return fixture;
  }

  function page(fixture: ReturnType<typeof ouvrir>) {
    return fixture.componentInstance as unknown as {
      ajouter(s: SujetVoeu): void;
      restants(): SujetVoeu[];
    };
  }

  function titres(el: HTMLElement): string[] {
    return [...el.querySelectorAll('.classement li a')].map((x) => x.textContent!.trim());
  }

  it('ne propose aucun classement à celui qui reprend un projet (US-80)', () => {
    const el = ouvrir({ ...ouverts, reprisDe: '2024-2025', sujetAffecte: a })
      .nativeElement as HTMLElement;
    expect(el.textContent).toContain('Vous reprenez votre projet de 2024-2025');
    expect(el.textContent).toContain('Projet repris');
    expect(el.textContent).not.toContain('Mon classement');
    expect(bouton(el, 'Enregistrer mes vœux')).toBeUndefined();
  });

  it('ne propose aucun classement à celui qui a déjà soutenu (US-80)', () => {
    const el = ouvrir({ ...ouverts, dejaSoutenu: '2024-2025' }).nativeElement as HTMLElement;
    expect(el.textContent).toContain('demandez au responsable de votre filière de vous réinscrire');
    expect(el.textContent).not.toContain('Mon classement');
  });

  it('classe des sujets, les réordonne et enregistre la liste', () => {
    const fixture = ouvrir(ouverts);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain("modifiables jusqu'au 15 mars 2026 inclus");
    expect(el.textContent).toContain("Aucun vœu pour l'instant.");
    expect(bouton(el, 'Enregistrer mes vœux')!.disabled).toBe(true);

    page(fixture).ajouter(b);
    page(fixture).ajouter(a);
    page(fixture).ajouter(c);
    fixture.detectChanges();
    expect(titres(el)).toEqual([
      'Bibliothèque numérique',
      'Application de stock',
      'Chatbot d’orientation',
    ]);
    expect(page(fixture).restants()).toEqual([d, e, f]);

    bouton(el, 'Monter Application de stock')!.click();
    fixture.detectChanges();
    bouton(el, 'Retirer Chatbot d’orientation')!.click();
    fixture.detectChanges();
    expect(titres(el)).toEqual(['Application de stock', 'Bibliothèque numérique']);
    expect(bouton(el, 'Monter Application de stock')!.disabled).toBe(true);
    expect(bouton(el, 'Descendre Bibliothèque numérique')!.disabled).toBe(true);

    bouton(el, 'Enregistrer mes vœux')!.click();
    const requete = http.expectOne('/api/voeux');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ version: null, sujets: [1, 2] });
    requete.flush({
      ...ouverts,
      version: 3,
      voeux: [
        { rang: 1, sujet: a },
        { rang: 2, sujet: b },
      ],
      modifiePar: 'Fatimé Haroun',
      modifieLe: '2026-01-20T10:00:00Z',
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Dernière modification par Fatimé Haroun le 20 janvier 2026');
    expect(bouton(el, 'Enregistrer mes vœux')!.disabled).toBe(true);
  });

  it('limite le classement à cinq sujets et permet d’annuler les modifications', () => {
    const fixture = ouvrir({
      ...ouverts,
      version: 2,
      voeux: [a, b, c, d].map((s, i) => ({ rang: i + 1, sujet: s })),
    });
    const el = fixture.nativeElement as HTMLElement;
    page(fixture).ajouter(e);
    page(fixture).ajouter(f);
    fixture.detectChanges();
    expect(titres(el).length).toBe(5);
    expect(el.textContent).toContain('Vous avez classé 5 sujets');

    bouton(el, 'Annuler les modifications')!.click();
    fixture.detectChanges();
    expect(titres(el).length).toBe(4);
    expect(bouton(el, 'Enregistrer mes vœux')!.disabled).toBe(true);
  });

  it('présente la liste commune d’un binôme et prévient de l’e-mail', () => {
    const fixture = ouvrir({ ...ouverts, taille: 2, camarade: 'Brahim Abakar' });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Liste commune avec Brahim Abakar');
    page(fixture).ajouter(a);
    fixture.detectChanges();
    bouton(el, 'Enregistrer mes vœux')!.click();
    http
      .expectOne('/api/voeux')
      .flush({ ...ouverts, taille: 2, camarade: 'Brahim Abakar', version: 1 });
  });

  it('affiche les vœux verrouillés, sans action, après la date limite', () => {
    const fixture = ouvrir({
      ...ouverts,
      ouverts: false,
      version: 4,
      voeux: [{ rang: 1, sujet: a }],
    });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain(
      'La date limite (15 mars 2026) est passée : vos vœux sont verrouillés.',
    );
    expect(titres(el)).toEqual(['Application de stock']);
    expect(bouton(el, 'Enregistrer mes vœux')).toBeUndefined();
    expect(bouton(el, 'Retirer Application de stock')).toBeUndefined();
  });

  it('annonce des vœux pas encore ouverts', () => {
    const el = ouvrir({ ...ouverts, dateLimite: null, ouverts: false })
      .nativeElement as HTMLElement;
    expect(el.textContent).toContain("La date limite des vœux n'est pas encore fixée");
    expect(bouton(el, 'Enregistrer mes vœux')).toBeUndefined();
  });

  it('affiche le conflit quand le binôme a modifié la liste, puis recharge', () => {
    const fixture = ouvrir({ ...ouverts, taille: 2, camarade: 'Brahim Abakar', version: 1 });
    const el = fixture.nativeElement as HTMLElement;
    page(fixture).ajouter(a);
    fixture.detectChanges();
    bouton(el, 'Enregistrer mes vœux')!.click();
    http.expectOne('/api/voeux').flush(
      {
        detail:
          'Brahim Abakar vient de modifier vos vœux : vérifiez la nouvelle liste avant d’enregistrer.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('vient de modifier vos vœux');
    bouton(el, 'Recharger')!.click();
    http.expectOne('/api/voeux').flush({ ...ouverts, version: 2, voeux: [{ rang: 1, sujet: b }] });
    fixture.detectChanges();
    expect(titres(el)).toEqual(['Bibliothèque numérique']);
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });

  it('garde le focus sur le sujet déplacé et annonce son nouveau rang (US-67)', async () => {
    const fixture = ouvrir(ouverts);
    const el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce').mockResolvedValue();
    page(fixture).ajouter(a);
    page(fixture).ajouter(b);
    page(fixture).ajouter(c);
    fixture.detectChanges();

    // Monté une fois, le sujet n'est pas encore en tête : le focus reste sur « Monter ».
    bouton(el, 'Monter Chatbot d’orientation')!.click();
    await fixture.whenStable();
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Monter Chatbot d’orientation');
    // Arrivé en tête, « Monter » se désactive : le focus passe sur « Descendre ».
    (document.activeElement as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(titres(el)[0]).toBe('Chatbot d’orientation');
    expect(document.activeElement?.getAttribute('aria-label')).toBe(
      'Descendre Chatbot d’orientation',
    );
    expect(annonce.mock.calls.map((appel) => appel[0])).toEqual([
      'Chatbot d’orientation : rang 2 sur 3',
      'Chatbot d’orientation : rang 1 sur 3',
    ]);
    el.remove();
  });

  it('après un retrait, donne le focus au sujet suivant et annonce le retrait (US-67)', async () => {
    const fixture = ouvrir(ouverts);
    const el = fixture.nativeElement as HTMLElement;
    document.body.append(el);
    const annonce = vi.spyOn(TestBed.inject(LiveAnnouncer), 'announce').mockResolvedValue();
    page(fixture).ajouter(a);
    page(fixture).ajouter(b);
    fixture.detectChanges();
    bouton(el, 'Retirer Application de stock')!.click();
    await fixture.whenStable();
    expect(document.activeElement?.getAttribute('aria-label')).toBe(
      'Retirer Bibliothèque numérique',
    );
    expect(annonce).toHaveBeenCalledWith('Application de stock retiré du classement');
    el.remove();
  });

  it('affiche le sujet attribué une fois l’affectation publiée', () => {
    const fixture = ouvrir({
      ...ouverts,
      ouverts: false,
      sujetAffecte: { ...b, encadrant: 'Nour Hissein', entreprise: 'Exemple Services SARL' },
    });
    const el = fixture.nativeElement as HTMLElement;
    const encart = el.querySelector('.sujet-affecte')!;
    expect(encart.textContent).toContain('Votre sujet de PFE');
    expect(encart.querySelector('a')!.textContent).toContain('Bibliothèque numérique');
    expect(encart.textContent).toContain('Encadrant : Nour Hissein (Exemple Services SARL)');
    // US-67 : une carte titrée, l'état en étiquette avec texte.
    expect(encart.getAttribute('aria-labelledby')).toBe('titre-sujet-affecte');
    const etat = encart.querySelector('app-etiquette')!;
    expect(etat.getAttribute('data-etat')).toBe('succes');
    expect(etat.textContent).toContain('Affectation publiée');
  });

  it('n’affiche pas d’encart sans sujet attribué', () => {
    const el = ouvrir(ouverts).nativeElement as HTMLElement;
    expect(el.querySelector('.sujet-affecte')).toBeNull();
  });
});
