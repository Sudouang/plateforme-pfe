import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import {
  avancement,
  depuis,
  indicateursEncadrant,
  TableauEncadrantComponent,
} from './tableau-encadrant';
import { TableauEncadrant } from './tableau-encadrant.api';

registerLocaleData(localeFr);

const URL = '/api/tableau-de-bord/encadrant';

const tableau: TableauEncadrant = {
  annee: '2026-2027',
  projets: [
    {
      id: 1,
      titre: "Supervision d'un réseau",
      filiere: 'RT',
      etudiants: 'Ali Haggar et Fatimé Ahmat',
      valides: 1,
      jalons: 5,
      retards: ['Conception', 'Maquettes'],
      derniereReunion: '2027-01-14',
      tachesEnRetard: 2,
      aRelire: 1,
    },
    {
      id: 2,
      titre: 'Annuaire du campus',
      filiere: 'RT',
      etudiants: 'Hassane Youssouf',
      valides: 3,
      jalons: 5,
      retards: [],
      derniereReunion: null,
      tachesEnRetard: 0,
      aRelire: 0,
    },
  ],
  aRelire: [
    {
      livrableId: 7,
      projetId: 1,
      projet: "Supervision d'un réseau",
      etudiants: 'Ali Haggar et Fatimé Ahmat',
      jalon: 'Maquettes',
      version: 1,
      deposeLe: '2027-01-12T09:00:00Z',
      jours: 3,
      enRetard: true,
    },
  ],
};

describe('depuis, avancement, indicateursEncadrant', () => {
  it('disent depuis quand la version attend et où en est le projet', () => {
    expect([depuis(0), depuis(1), depuis(4)]).toEqual([
      "déposé aujourd'hui",
      'déposé hier',
      'déposé il y a 4 jours',
    ]);
    expect(avancement(0, 5)).toBe('0 jalon validé sur 5');
    expect(avancement(1, 5)).toBe('1 jalon validé sur 5');
    expect(avancement(3, 5)).toBe('3 jalons validés sur 5');
  });

  it('comptent seulement ce que l’API fournit : projets, versions à relire, retards', () => {
    const valeurs = (v: TableauEncadrant) =>
      indicateursEncadrant(v).map((i) => [i.libelle, i.valeur, i.detail]);
    expect(valeurs(tableau)).toEqual([
      ['Projets encadrés', 2, null],
      ['Versions à relire', 1, 'dont 1 déposée en retard'],
      ['Projets en retard', 1, 'sur 2, au moins un jalon en retard'],
    ]);
    const calme = { ...tableau, projets: [tableau.projets[1]], aRelire: [] };
    expect(valeurs(calme)).toEqual([
      ['Projets encadrés', 1, null],
      ['Versions à relire', 0, null],
      ['Projets en retard', 0, 'aucun jalon en retard'],
    ]);
  });
});

describe('TableauEncadrantComponent', () => {
  let fixture: ComponentFixture<TableauEncadrantComponent>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TableauEncadrantComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    fixture = TestBed.createComponent(TableauEncadrantComponent);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  function charger(v: TableauEncadrant) {
    http.expectOne(URL).flush(v);
    fixture.detectChanges();
  }

  function el(selecteur: string): HTMLElement {
    return fixture.nativeElement.querySelector(selecteur);
  }

  function texte(e: Element = fixture.nativeElement): string {
    return (e.textContent ?? '').replace(/\s+/g, ' ');
  }

  it('montre les versions à relire et les projets avec leur avancement', () => {
    charger(tableau);
    expect(texte()).toContain('Année 2026-2027.');
    const aRelire = el('.a-relire li');
    expect(texte(aRelire)).toContain("Maquettes (v1) · Supervision d'un réseau");
    expect(texte(aRelire)).toContain(
      'Ali Haggar et Fatimé Ahmat, déposé il y a 3 jours (12 janvier)',
    );
    expect(aRelire.querySelector('app-etiquette[data-etat="attention"]')?.textContent).toContain(
      'Déposé en retard',
    );
    // US-64 : les en-têtes de carte portent le nombre de versions et de projets.
    expect(el('#titre-relire .compteur').textContent).toBe('1');
    expect(el('#titre-projets .compteur').textContent).toBe('2');
    expect(el('a[href="/jalons"]').textContent).toContain('Relire sur la page Jalons');

    const projets = fixture.nativeElement.querySelectorAll('.projets li');
    expect(projets).toHaveLength(2);
    expect(projets[0].classList).toContain('en-retard');
    expect(texte(projets[0])).toContain('1 jalon validé sur 5');
    expect(texte(projets[0])).toContain('En retard : Conception, Maquettes');
    expect(texte(projets[0])).toContain(
      'Dernière réunion le 14 janvier · 2 tâches en retard · 1 version à relire',
    );
    const barre = projets[0].querySelector('[role="progressbar"]');
    expect(barre.getAttribute('aria-valuenow')).toBe('1');
    expect(barre.getAttribute('aria-valuemax')).toBe('5');
    expect(barre.getAttribute('aria-valuetext')).toBe('1 jalon validé sur 5');
    expect((projets[0].querySelector('.rempli') as HTMLElement).style.width).toBe('20%');
    expect(projets[1].classList).not.toContain('en-retard');
    expect(texte(projets[1])).toContain('3 jalons validés sur 5');
    expect(texte(projets[1])).toContain('Aucune réunion consignée');
    expect(projets[1].querySelector('.retard')).toBeNull();
  });

  it('résume le tableau en cartes indicateurs (US-66)', () => {
    charger(tableau);
    const cartes = Array.from(
      fixture.nativeElement.querySelectorAll('.chiffres app-carte-indicateur'),
    ) as HTMLElement[];
    expect(cartes.map((c) => texte(c.querySelector('.libelle')!))).toEqual([
      'Projets encadrés',
      'Versions à relire',
      'Projets en retard',
    ]);
    expect(cartes.map((c) => texte(c.querySelector('.valeur')!))).toEqual(['2', '1', '1']);
    expect(texte(cartes[2])).toContain('au moins un jalon en retard');
    // Un enseignant qui n'est pas responsable n'a pas de lien vers les statistiques.
    expect(el('a[href="/statistiques"]')).toBeNull();
  });

  it('dit quand rien ne reste à relire ou que le calendrier manque', () => {
    charger({
      ...tableau,
      projets: [{ ...tableau.projets[1], jalons: 0, valides: 0 }],
      aRelire: [],
    });
    expect(el('section[aria-labelledby="titre-relire"] app-etat-vide').textContent).toContain(
      "Aucune version n'attend votre relecture.",
    );
    expect(el('#titre-relire .compteur')).toBeNull();
    expect(texte()).toContain("Le calendrier des jalons n'est pas encore fixé.");
    expect(el('[role="progressbar"]')).toBeNull();
  });

  it("dit quand l'encadrant ne suit aucun projet", () => {
    charger({ annee: '2026-2027', projets: [], aRelire: [] });
    expect(texte()).toContain("Vous n'encadrez aucun projet cette année.");
    expect(el('.projets')).toBeNull();
    expect(el('.chiffres')).toBeNull();
  });

  it('propose de réessayer en cas d’erreur', () => {
    http
      .expectOne(URL)
      .flush(
        { detail: "Aucune année universitaire n'est active." },
        { status: 409, statusText: 'Conflit' },
      );
    fixture.detectChanges();
    expect(el('[role="alert"]').textContent).toContain("Aucune année universitaire n'est active.");
    (el('[role="alert"] button') as HTMLButtonElement).click();
    charger(tableau);
    expect(el('[role="alert"]')).toBeNull();
    expect(fixture.nativeElement.querySelectorAll('.projets li')).toHaveLength(2);
  });
});

describe('TableauEncadrantComponent, pour un responsable de filière', () => {
  beforeEach(() => {
    // Règle de l'US-35 : le responsable reçoit le tableau de bord de l'encadrant.
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: {
          id: 4,
          nom: 'Abakar',
          prenom: 'Abdel',
          email: 'abdel.abakar@insta.example',
          role: 'RESPONSABLE',
        },
      }),
    );
    TestBed.configureTestingModule({
      imports: [TableauEncadrantComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  afterEach(() => sessionStorage.clear());

  it('ajoute un lien vers les statistiques de sa filière', () => {
    const fixture = TestBed.createComponent(TableauEncadrantComponent);
    fixture.detectChanges();
    TestBed.inject(HttpTestingController).expectOne(URL).flush(tableau);
    fixture.detectChanges();
    const lien: HTMLElement = fixture.nativeElement.querySelector('a[href="/statistiques"]');
    expect(lien.textContent).toContain('Statistiques de ma filière');
    expect(fixture.nativeElement.querySelector('h1').textContent).toContain('Bonjour Abdel');
  });
});
