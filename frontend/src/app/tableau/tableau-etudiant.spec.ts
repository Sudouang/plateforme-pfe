import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import {
  etatBinome,
  etatVoeux,
  indicateursEtudiant,
  libelleEtat,
  quand,
  TableauEtudiantComponent,
} from './tableau-etudiant';
import { Echeance, Etapes, TableauEtudiant } from './tableau-etudiant.api';

registerLocaleData(localeFr);

const etapes: Etapes = {
  binomesAutorises: true,
  binomeComplet: false,
  camarade: null,
  invitationEnvoyee: null,
  invitationsRecues: 0,
  voeux: 0,
  dateLimiteVoeux: null,
  voeuxOuverts: false,
};

function echeance(e: Partial<Echeance>): Echeance {
  return {
    jalonId: 1,
    nom: 'Cahier des charges',
    dateLimite: '2027-01-15',
    jours: 3,
    etat: 'AUCUN',
    version: null,
    ...e,
  };
}

const avecProjet: TableauEtudiant = {
  annee: '2026-2027',
  filiere: 'RT',
  projet: {
    id: 5,
    titre: "Supervision d'un réseau",
    encadrant: 'Hawa Ahmat',
    entreprise: null,
    etudiants: 'Ali Haggar et Fatimé Ahmat',
  },
  etapes: null,
  prochaine: echeance({
    jalonId: 3,
    nom: 'Rapport intermédiaire',
    dateLimite: '2027-01-22',
    jours: 5,
    etat: 'A_REVOIR',
    version: 1,
  }),
  retards: [echeance({ jalonId: 2, nom: 'Conception', jours: -2 })],
  relectures: [
    {
      jalon: 'Rapport intermédiaire',
      version: 1,
      statut: 'A_REVOIR',
      commentaire: 'Préciser le périmètre.',
      reluPar: 'Hawa Ahmat',
      reluLe: '2027-01-16T10:00:00Z',
    },
    {
      jalon: 'Cahier des charges',
      version: 2,
      statut: 'VALIDE',
      commentaire: null,
      reluPar: 'Hawa Ahmat',
      reluLe: '2027-01-12T10:00:00Z',
    },
  ],
  reunion: {
    id: 9,
    date: '2027-01-14',
    resume: 'Revue du cahier des charges.',
    encadrant: 'Hawa Ahmat',
    taches: 3,
    aFaire: [
      { id: 1, libelle: 'Corriger le périmètre', echeance: '2027-01-19', enRetard: false },
      { id: 3, libelle: 'Installer le banc de test', echeance: '2027-01-16', enRetard: true },
    ],
  },
  resultatPublie: false,
};

describe('quand, libelleEtat, etatBinome, etatVoeux', () => {
  it('disent le temps restant', () => {
    expect([quand(0), quand(1), quand(5), quand(-1), quand(-4)]).toEqual([
      "aujourd'hui",
      'demain',
      'dans 5 jours',
      'hier',
      'il y a 4 jours',
    ]);
  });

  it("disent l'état du livrable", () => {
    expect(libelleEtat(echeance({}))).toBe('Rien déposé');
    expect(libelleEtat(echeance({ etat: 'EN_ATTENTE', version: 2 }))).toBe(
      'Déposé (v2), en attente de relecture',
    );
    expect(libelleEtat(echeance({ etat: 'A_REVOIR', version: 1 }))).toBe(
      'À revoir (v1) : déposez une version corrigée',
    );
    expect(libelleEtat(echeance({ etat: 'VALIDE', version: 3 }))).toBe('Validé (v3)');
  });

  it('disent où en est le binôme', () => {
    expect(etatBinome(etapes)).toBe('Vous êtes seul pour le moment.');
    expect(etatBinome({ ...etapes, binomesAutorises: false })).toContain('seul cette année');
    expect(etatBinome({ ...etapes, binomeComplet: true, camarade: 'Fatimé Ahmat' })).toBe(
      'Vous formez un binôme avec Fatimé Ahmat.',
    );
    expect(etatBinome({ ...etapes, invitationEnvoyee: 'Fatimé Ahmat' })).toContain(
      'Invitation envoyée à Fatimé Ahmat',
    );
    expect(etatBinome({ ...etapes, invitationsRecues: 1 })).toContain('reçu une invitation');
    expect(etatBinome({ ...etapes, invitationsRecues: 2 })).toContain('reçu 2 invitations');
  });

  it('disent où en sont les vœux', () => {
    expect(etatVoeux(etapes)).toBe("Aucun vœu classé. La date limite n'est pas encore fixée.");
    expect(
      etatVoeux({ ...etapes, voeux: 1, dateLimiteVoeux: '2027-01-20', voeuxOuverts: true }),
    ).toBe("1 vœu classé. Modifiables jusqu'au");
    expect(etatVoeux({ ...etapes, voeux: 3, dateLimiteVoeux: '2027-01-02' })).toBe(
      '3 vœux classés. Campagne close depuis le',
    );
  });
});

describe('indicateursEtudiant', () => {
  const valeurs = (v: TableauEtudiant) =>
    indicateursEtudiant(v).map((i) => [i.libelle, i.valeur, i.detail]);

  it('reprennent les jours, les retards et les tâches fournis par l’API', () => {
    expect(valeurs(avecProjet)).toEqual([
      ['Prochaine échéance', 'Dans 5 jours', 'Rapport intermédiaire'],
      ['Jalons en retard', 1, 'Conception'],
      ['Tâches à faire', 2, 'sur 3 tâches de la dernière réunion'],
    ]);
  });

  it('affichent tels quels les jours calculés par le serveur, sans recompter', () => {
    const avec = (jours: number) =>
      indicateursEtudiant({ ...avecProjet, prochaine: echeance({ jours }) })[0].valeur;
    expect([avec(0), avec(1), avec(12)]).toEqual(["Aujourd'hui", 'Demain', 'Dans 12 jours']);
  });

  it('disent quand rien n’est prévu', () => {
    expect(valeurs({ ...avecProjet, prochaine: null, retards: [], reunion: null })).toEqual([
      ['Prochaine échéance', '—', 'Aucun jalon à venir'],
      ['Jalons en retard', 0, 'Aucun retard'],
      ['Tâches à faire', 0, 'Aucune réunion consignée'],
    ]);
  });
});

describe('TableauEtudiantComponent', () => {
  let fixture: ComponentFixture<TableauEtudiantComponent>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TableauEtudiantComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    fixture = TestBed.createComponent(TableauEtudiantComponent);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  function charger(v: TableauEtudiant) {
    http.expectOne('/api/tableau-de-bord/etudiant').flush(v);
    fixture.detectChanges();
  }

  function texte(): string {
    return fixture.nativeElement.textContent.replace(/\s+/g, ' ');
  }

  it('montre le sujet, la prochaine échéance, les retards, les retours et la réunion', () => {
    charger(avecProjet);
    expect(texte()).toContain("Supervision d'un réseau");
    expect(texte()).toContain('Encadré par Hawa Ahmat');
    expect(texte()).toContain('Rapport intermédiaire');
    expect(texte()).toContain('vendredi 22 janvier, dans 5 jours');
    expect(fixture.nativeElement.querySelector('.etat').textContent).toContain('À revoir (v1)');
    expect(fixture.nativeElement.querySelector('.retards').textContent).toContain(
      'Conception, date limite il y a 2 jours : Rien déposé',
    );
    const retours = fixture.nativeElement.querySelectorAll('.retour');
    expect(retours).toHaveLength(2);
    expect(retours[0].textContent).toContain('Préciser le périmètre.');
    expect(retours[1].querySelector('blockquote')).toBeNull();
    expect(texte()).toContain('Revue du cahier des charges.');
    expect(texte()).toContain('À faire (2 sur 3 tâches)');
    expect(fixture.nativeElement.querySelector('.taches .en-retard').textContent).toContain(
      'En retard',
    );
    expect(fixture.nativeElement.querySelector('.carte .etapes')).toBeNull();
  });

  it('signale le résultat publié par un lien, sans note, et ne dit rien avant (US-53)', () => {
    charger(avecProjet);
    expect(fixture.nativeElement.querySelector('[data-resultat]')).toBeNull();
    expect(texte()).not.toMatch(/résultat|note/i);

    fixture = TestBed.createComponent(TableauEtudiantComponent);
    fixture.detectChanges();
    charger({ ...avecProjet, resultatPublie: true });
    const carte = fixture.nativeElement.querySelector('[data-resultat]') as HTMLElement;
    expect(carte.textContent).toContain('Votre résultat est publié');
    expect(carte.textContent).not.toMatch(/\d/);
    expect(carte.querySelector('a')?.getAttribute('href')).toBe('/soutenances/mes-soutenances');
  });

  it('renvoie celui qui a déjà soutenu vers son résultat (US-80)', () => {
    charger({ ...avecProjet, projet: null, dejaSoutenu: '2024-2025' });
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Vous avez soutenu votre projet en 2024-2025');
    expect(el.querySelector('a[href="/soutenances/mes-soutenances"]')).not.toBeNull();
    expect(el.textContent).not.toContain('En attendant votre sujet');
  });

  it('résume le projet en cartes indicateurs (US-66)', () => {
    charger(avecProjet);
    const cartes = Array.from(
      fixture.nativeElement.querySelectorAll('.chiffres app-carte-indicateur'),
    ) as HTMLElement[];
    expect(cartes.map((c) => c.querySelector('.valeur')?.textContent)).toEqual([
      'Dans 5 jours',
      '1',
      '2',
    ]);
    expect(cartes[1].querySelector('.detail')?.textContent).toBe('Conception');
    expect(cartes[0].querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });

  it("dit quand rien n'est encore là", () => {
    charger({
      ...avecProjet,
      projet: { ...avecProjet.projet!, entreprise: 'Société fictive' },
      prochaine: null,
      retards: [],
      relectures: [],
      reunion: { ...avecProjet.reunion!, aFaire: [] },
    });
    expect(texte()).toContain('(Société fictive)');
    expect(texte()).toContain('Aucun jalon à venir.');
    expect(texte()).toContain('Aucune relecture pour le moment.');
    expect(texte()).toContain('Toutes les tâches sont faites.');
    expect(fixture.nativeElement.querySelector('.retards')).toBeNull();
  });

  it("montre les étapes avant l'affectation", () => {
    charger({
      ...avecProjet,
      projet: null,
      etapes: {
        ...etapes,
        invitationEnvoyee: 'Fatimé Ahmat',
        voeux: 2,
        dateLimiteVoeux: '2027-01-20',
        voeuxOuverts: true,
      },
      prochaine: null,
      retards: [],
      relectures: [],
      reunion: null,
    });
    expect(texte()).toContain('En attendant votre sujet');
    expect(texte()).toContain('Invitation envoyée à Fatimé Ahmat');
    expect(texte()).toContain("2 vœux classés. Modifiables jusqu'au 20 janvier 2027.");
    const liens = [...fixture.nativeElement.querySelectorAll('.etapes a')].map((a: Element) =>
      a.getAttribute('href'),
    );
    expect(liens).toEqual(['/binome', '/voeux']);
    expect(texte()).not.toContain('Prochaine échéance');
  });

  it('propose de réessayer en cas d’erreur', () => {
    http
      .expectOne('/api/tableau-de-bord/etudiant')
      .flush(
        { detail: "Aucune année universitaire n'est active." },
        { status: 409, statusText: 'Conflit' },
      );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      "Aucune année universitaire n'est active.",
    );
    (fixture.nativeElement.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    charger({ ...avecProjet, reunion: null });
    expect(texte()).toContain('Aucune réunion consignée pour le moment.');
  });
});
