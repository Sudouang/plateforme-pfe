import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { chiffresActivite, TableauAdministrateurComponent } from './tableau-administrateur';
import { TableauAdministrateur as Vue } from './tableau-administrateur.api';

const vue: Vue = {
  comptesActifs: 8,
  joursConnexion: 30,
  roles: [
    { role: 'ETUDIANT', actifs: 3, desactives: 1, connectesRecemment: 1, jamaisConnectes: 1 },
    { role: 'ENSEIGNANT', actifs: 2, desactives: 0, connectesRecemment: 1, jamaisConnectes: 1 },
    { role: 'RESPONSABLE', actifs: 1, desactives: 0, connectesRecemment: 0, jamaisConnectes: 1 },
    { role: 'ADMINISTRATEUR', actifs: 1, desactives: 0, connectesRecemment: 1, jamaisConnectes: 0 },
    {
      role: 'ENCADRANT_EXTERNE',
      actifs: 1,
      desactives: 0,
      connectesRecemment: 0,
      jamaisConnectes: 1,
    },
  ],
  departements: [
    {
      id: 1,
      code: 'GI',
      nom: 'Génie informatique',
      actif: true,
      enseignants: 1,
      responsables: 1,
      filieres: [
        {
          id: 1,
          code: 'GL',
          nom: 'Génie logiciel',
          active: true,
          etudiants: 1,
          dejaSoutenu: 0,
          connectesRecemment: 0,
          jamaisConnectes: 0,
        },
        {
          id: 2,
          code: 'ANC',
          nom: 'Ancienne filière',
          active: false,
          etudiants: 2,
          dejaSoutenu: 1,
          connectesRecemment: 1,
          jamaisConnectes: 1,
        },
      ],
    },
    {
      id: 2,
      code: 'HYD',
      nom: 'Hydraulique',
      actif: false,
      enseignants: 1,
      responsables: 0,
      filieres: [],
    },
  ],
  joursActivite: 7,
  activite: {
    sujetsSoumis: 1,
    livrablesDeposes: 2,
    relectures: 3,
    reunions: 4,
    nouveauxComptes: 5,
  },
};

describe('TableauAdministrateurComponent', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<TableauAdministrateurComponent>;

  function charger(v: Vue | null = vue): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TableauAdministrateurComponent);
    fixture.detectChanges();
    const requete = http.expectOne('/api/tableau-de-bord/administrateur');
    if (v) {
      requete.flush(v);
    } else {
      requete.flush({ detail: "L'opération a échoué." }, { status: 500, statusText: 'Erreur' });
    }
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  it("montre l'activité des derniers jours", () => {
    const el = charger();
    expect(el.querySelector('#titre-activite')?.textContent).toContain(
      'Activité des 7 derniers jours',
    );
    // US-66 : chaque chiffre est une carte indicateur, avec son libellé et une icône décorative.
    const cartes = Array.from(el.querySelectorAll('.activite app-carte-indicateur'));
    expect(cartes.map((c) => c.querySelector('.valeur')?.textContent)).toEqual([
      '1',
      '2',
      '3',
      '4',
      '5',
    ]);
    expect(cartes[0].querySelector('.libelle')?.textContent).toBe('Sujets soumis');
    expect(cartes[0].querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('montre les comptes par rôle avec leurs connexions', () => {
    const el = charger();
    expect(el.querySelector('#titre-roles')?.textContent).toContain('8 actifs');
    const lignes = el.querySelectorAll('section[aria-labelledby="titre-roles"] tbody tr');
    expect(lignes.length).toBe(5);
    const premiere = Array.from(lignes[0].children).map((c) => c.textContent?.trim());
    expect(premiere).toEqual(['Étudiant', '3', '1', '1', '1']);
    expect(lignes[4].querySelector('th')?.textContent).toBe('Encadrant externe');
    expect(el.textContent).toContain('Connectés (30 j)');
  });

  it('répartit les comptes par département et par filière', () => {
    const el = charger();
    const departements = el.querySelectorAll('.departement');
    expect(departements.length).toBe(2);
    expect(departements[0].querySelector('.sous')?.textContent).toContain(
      '1 enseignant · 1 responsable',
    );
    const filieres = departements[0].querySelectorAll('tbody tr');
    expect(filieres[1].classList).toContain('inactif');
    expect(filieres[1].textContent).toContain('Désactivée');
    expect(filieres[1].textContent).toContain('dont 1 ayant déjà soutenu');
    expect(filieres[0].textContent).not.toContain('ayant déjà soutenu');
    expect(departements[1].querySelector('h3')?.textContent).toContain('Désactivé');
    expect(departements[1].textContent).toContain('Aucune filière active.');
  });

  it("affiche l'erreur et propose de réessayer", () => {
    const el = charger(null);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain("L'opération a échoué.");
    (el.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    http.expectOne('/api/tableau-de-bord/administrateur').flush(vue);
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')).toBeNull();
  });
});

describe('chiffresActivite', () => {
  it("garde l'ordre d'affichage", () => {
    expect(chiffresActivite(vue.activite).map((c) => c.libelle)).toEqual([
      'Sujets soumis',
      'Livrables déposés',
      'Relectures',
      'Réunions saisies',
      'Nouveaux comptes',
    ]);
  });
});
