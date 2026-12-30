import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AuthService } from '../core/auth/auth.service';
import { NotificationsService } from '../notifications/notifications.service';
import { capitale, MesSoutenances } from './mes-soutenances';
import { AnneePrecedente, MaSoutenance } from './mes-soutenances.api';

registerLocaleData(localeFr);

const URL = '/api/soutenances/mes-soutenances';
const PRECEDENTES = URL + '/annees-precedentes';

const soutenance = (surcharge: Partial<MaSoutenance> = {}): MaSoutenance => ({
  soutenanceId: 11,
  filiereCode: 'RT',
  filiereNom: 'Réseaux et télécommunications',
  planifiee: true,
  date: '2027-06-14',
  heureDebut: '08:00:00',
  heureFin: '09:00:00',
  salle: 'Salle A',
  projet: 'Annuaire LDAP',
  etudiants: ['Abdel Mahamat', 'Fatimé Ali'],
  jury: [
    { role: 'président', nom: 'Kaltouma Djibrine' },
    { role: 'rapporteur', nom: 'Mariam Moussa' },
    { role: 'encadrant', nom: 'Idriss Saleh' },
  ],
  role: null,
  aNoter: null,
  commencee: false,
  passee: false,
  ...surcharge,
});

describe('capitale', () => {
  it('met la première lettre en majuscule, sans toucher au reste', () => {
    expect(capitale('invité(e), encadrant du projet')).toBe('Invité(e), encadrant du projet');
    expect(capitale('président')).toBe('Président');
  });
});

describe('MesSoutenances', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<MesSoutenances>;

  function ouvrir(): HTMLElement {
    TestBed.configureTestingModule({
      imports: [MesSoutenances],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MesSoutenances);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function repondre(liste: MaSoutenance[]): void {
    const requete = http.expectOne(URL);
    expect(requete.request.method).toBe('GET');
    // L'identité vient du jeton : aucun paramètre.
    expect(requete.request.params.keys()).toEqual([]);
    requete.flush(liste);
    fixture.detectChanges();
  }

  function ouvrirCommeEtudiant(precedentes: AnneePrecedente[] | null = []): HTMLElement {
    TestBed.overrideProvider(AuthService, {
      useValue: { aLeRole: (role: string) => role === 'ETUDIANT' },
    });
    const page = ouvrir();
    if (precedentes) {
      http.expectOne(PRECEDENTES).flush(precedentes);
      fixture.detectChanges();
    }
    return page;
  }

  const RESULTAT = { noteFinale: 14.33, publieLe: '2026-12-29T10:00:00Z', criteres: [] };

  it('montre à l’étudiant ses années précédentes, avec son résultat publié, en un seul appel', () => {
    const page = ouvrirCommeEtudiant([
      { annee: '2025-2026', soutenances: [soutenance({ soutenanceId: 5, projet: 'Capteurs' })] },
      {
        annee: '2024-2025',
        soutenances: [
          soutenance({ soutenanceId: 4, projet: 'Routage' }),
          soutenance({ soutenanceId: null, planifiee: false, projet: 'Wi-Fi', jury: [] }),
        ],
      },
    ]);
    repondre([]);
    http.expectOne('/api/soutenances/mes-resultats').flush([{ ...RESULTAT, soutenanceId: 5 }]);
    fixture.detectChanges();

    const partie = page.querySelector('[data-precedentes]')!;
    expect(partie.querySelector('h2')?.textContent).toBe('Années précédentes');
    const annees = [...partie.querySelectorAll(':scope > h3')].map((h) => h.textContent);
    expect(annees).toEqual(['Année 2025-2026', 'Année 2024-2025']);
    const cartes = [...partie.querySelectorAll('[data-soutenance]')];
    expect(cartes[0].textContent).toContain('lundi 14 juin 2027');
    expect(cartes[0].textContent).toContain('Salle A');
    expect(cartes[0].querySelectorAll('.jury li').length).toBe(3);
    expect(cartes[0].querySelector('[data-resultat]')?.textContent).toContain('14,33 / 20');
    // Un résultat non publié : aucun mot, pas même « en attente ».
    expect(cartes[1].textContent).not.toMatch(/résultat|publi|note/i);
    expect(partie.querySelector('[data-non-planifiee]')?.textContent).toContain(
      'Aucune soutenance n’a été planifiée',
    );
    // Titres lus dans l'ordre : 2, 3, puis 4 pour la carte et 5 pour le résultat.
    expect(cartes[0].querySelector('h2')?.getAttribute('aria-level')).toBe('4');
    expect(cartes[0].querySelector('[data-resultat] h3')?.getAttribute('aria-level')).toBe('5');
    // L'année active, elle, n'a rien.
    expect(page.querySelector('app-etat-vide')).not.toBeNull();
  });

  it('rend le focus au titre de la page si « Réessayer » ne trouve aucune année précédente', async () => {
    const page = ouvrirCommeEtudiant(null);
    document.body.appendChild(page);
    repondre([]);
    http.expectOne(PRECEDENTES).error(new ProgressEvent('error'));
    fixture.detectChanges();
    page.querySelector<HTMLButtonElement>('[data-reessayer-precedentes]')!.click();
    http.expectOne(PRECEDENTES).flush([]);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(document.activeElement).toBe(page.querySelector('h1'));
    page.remove();
  });

  it('ne parle pas d’années précédentes sans année passée, ni à un juré', () => {
    const page = ouvrirCommeEtudiant([]);
    repondre([]);
    expect(page.textContent).not.toContain('précédente');

    TestBed.resetTestingModule();
    ouvrir();
    http.expectNone(PRECEDENTES);
    repondre([]);
  });

  it('garde les soutenances de l’année si les années précédentes ne se chargent pas, puis réessaie', async () => {
    const page = ouvrirCommeEtudiant(null);
    document.body.appendChild(page);
    repondre([soutenance({ soutenanceId: null })]);
    http
      .expectOne(PRECEDENTES)
      .flush({ detail: 'Erreur fictive.' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(page.querySelectorAll('[data-soutenance]').length).toBe(1);
    expect(page.querySelector('[role="alert"]')?.textContent).toContain('Erreur fictive.');

    page.querySelector<HTMLButtonElement>('[data-reessayer-precedentes]')!.click();
    http
      .expectOne(PRECEDENTES)
      .flush([{ annee: '2025-2026', soutenances: [soutenance({ soutenanceId: null })] }]);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(page.querySelector('[role="alert"]')).toBeNull();
    expect(document.activeElement?.textContent).toBe('Années précédentes');
    page.remove();
  });

  afterEach(() => http.verify());

  it('relie le résultat de l’étudiant à sa soutenance par son identifiant, pas par le titre', () => {
    const page = ouvrirCommeEtudiant();
    repondre([soutenance({ soutenanceId: 11 }), soutenance({ soutenanceId: 12 })]);
    http
      .match('/api/soutenances/mes-resultats')
      .forEach((q) => q.flush([{ ...RESULTAT, soutenanceId: 12 }]));
    fixture.detectChanges();

    const cartes = [...page.querySelectorAll('[data-soutenance]')];
    expect(cartes[0].textContent).not.toMatch(/résultat|publi/i);
    expect(cartes[1].querySelector('[data-resultat]')?.textContent).toContain('14,33 / 20');
  });

  it('garde la date, la salle et le jury quand le résultat ne se charge pas', () => {
    const page = ouvrirCommeEtudiant();
    repondre([soutenance()]);
    http
      .expectOne('/api/soutenances/mes-resultats')
      .flush({ detail: 'Erreur fictive.' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();

    const carte = page.querySelector('[data-soutenance]')!;
    expect(carte.textContent).toContain('lundi 14 juin 2027');
    expect(carte.textContent).toContain('Salle A');
    expect(carte.querySelectorAll('.jury li').length).toBe(3);
    expect(page.querySelectorAll('[role="alert"]').length).toBe(1);
    expect(carte.querySelector('app-mon-resultat [role="alert"]')).not.toBeNull();
  });

  it('ne demande aucun résultat pour un juré ni pour un projet non placé', () => {
    const page = ouvrir();
    repondre([soutenance({ role: 'président', aNoter: 11 })]);
    expect(page.querySelector('app-mon-resultat')).toBeNull();

    TestBed.resetTestingModule();
    const etudiant = ouvrirCommeEtudiant();
    repondre([soutenance({ soutenanceId: null, planifiee: false, date: null, jury: [] })]);
    expect(etudiant.querySelector('app-mon-resultat')).toBeNull();
  });

  it('mène le membre du jury à ses notes, en disant quand la saisie s’ouvre', () => {
    const page = ouvrir();
    repondre([
      soutenance({ projet: 'Un', role: 'président', aNoter: 7 }),
      soutenance({ projet: 'Deux', role: 'président', aNoter: 8, commencee: true }),
      soutenance({ projet: 'Trois' }),
    ]);
    const cartes = [...page.querySelectorAll('[data-soutenance]')];
    expect(cartes[0].querySelector('[data-noter]')?.textContent).toContain(
      'Saisie des notes ouverte dès 08:00 ce jour-là.',
    );
    expect(cartes[0].querySelector('a')?.getAttribute('aria-label')).toBe(
      'Voir les critères de notation : Un',
    );
    const lien = cartes[1].querySelector('a')!;
    expect(lien.textContent).toContain('Saisir mes notes');
    expect(lien.getAttribute('href')).toBe('/8/notes');
    expect(cartes[2].querySelector('a')).toBeNull();
  });

  it('affiche la soutenance de l’étudiant avec la date, les heures, la salle et le jury', () => {
    const page = ouvrir();
    expect(page.querySelector('app-chargement')).not.toBeNull();
    repondre([soutenance()]);

    const carte = page.querySelector('[data-soutenance]')!;
    expect(carte.textContent).toContain('lundi 14 juin 2027');
    expect(carte.textContent).toContain('08:00 – 09:00');
    expect(carte.textContent).toContain('Salle A');
    expect(carte.textContent).toContain('« Annuaire LDAP »');
    expect(carte.textContent).toContain('Abdel Mahamat et Fatimé Ali');
    const jury = [...carte.querySelectorAll('.jury li')].map((li) => li.textContent?.trim());
    expect(jury).toEqual([
      'Président : Kaltouma Djibrine',
      'Rapporteur : Mariam Moussa',
      'Encadrant : Idriss Saleh',
    ]);
    // Un étudiant n'a pas de rôle de jury.
    expect(carte.querySelector('[data-role]')).toBeNull();
    expect(carte.textContent).not.toContain('Passée');
    expect(page.querySelector('app-chargement')).toBeNull();
  });

  it('donne au juré et à l’encadrant externe leur rôle, avec une majuscule', () => {
    const page = ouvrir();
    repondre([
      soutenance({ role: 'rapporteur' }),
      soutenance({ projet: 'Routage', role: 'invité(e), encadrant du projet' }),
    ]);

    const roles = [...page.querySelectorAll('[data-role]')].map((e) => e.textContent?.trim());
    expect(roles).toEqual(['Rapporteur', 'Invité(e), encadrant du projet']);
  });

  it('garde l’ordre du serveur et dit « Passée » en texte, avec une icône', () => {
    const page = ouvrir();
    repondre([
      soutenance({ passee: true, filiereCode: 'IG', heureDebut: '07:00:00', heureFin: '08:00:00' }),
      soutenance({ heureDebut: '09:00:00', heureFin: '10:00:00' }),
    ]);

    const cartes = [...page.querySelectorAll('[data-soutenance]')];
    expect(cartes.map((c) => c.querySelector('.heures')?.textContent?.trim())).toEqual([
      '07:00 – 08:00',
      '09:00 – 10:00',
    ]);
    const etiquette = cartes[0].querySelector('app-etiquette')!;
    expect(etiquette.textContent).toContain('Passée');
    expect(etiquette.querySelector('mat-icon')?.textContent?.trim()).toBe('check');
    expect(cartes[1].querySelector('app-etiquette')).toBeNull();
  });

  it('dit « pas encore planifiée » pour un projet non placé, sans date ni jury', () => {
    const page = ouvrir();
    repondre([
      soutenance({
        planifiee: false,
        projet: 'Capteurs',
        etudiants: ['Hawa Ahmat'],
        date: null,
        heureDebut: null,
        heureFin: null,
        salle: null,
        jury: [],
      }),
    ]);

    expect(page.querySelector('[data-non-planifiee]')?.textContent).toContain(
      'Votre soutenance n’est pas encore planifiée',
    );
    expect(page.textContent).toContain('Capteurs');
    expect(page.querySelector('[data-soutenance]')).toBeNull();
    expect(page.querySelector('app-etat-vide')).toBeNull();
  });

  it('dit qu’aucune soutenance n’est publiée quand la liste est vide, sans parler de brouillon', () => {
    const page = ouvrir();
    repondre([]);

    expect(page.querySelector('app-etat-vide')?.textContent).toContain(
      'Aucune soutenance publiée pour vous pour le moment.',
    );
    expect(page.textContent).not.toMatch(/brouillon|retir/i);
    expect(page.querySelector('[data-non-planifiee]')).toBeNull();
  });

  it('affiche l’erreur et recharge avec « Réessayer »', () => {
    const page = ouvrir();
    http
      .expectOne(URL)
      .flush({ detail: 'Le serveur est indisponible.' }, { status: 503, statusText: 'Erreur' });
    fixture.detectChanges();

    const alerte = page.querySelector('[role="alert"]')!;
    expect(alerte.textContent).toContain('Le serveur est indisponible.');
    expect(page.querySelector('app-etat-vide')).toBeNull();
    expect(page.textContent).not.toContain('pas encore planifiée');

    (page.querySelector('[data-reessayer]') as HTMLButtonElement).click();
    fixture.detectChanges();
    repondre([soutenance()]);
    expect(page.querySelector('[role="alert"]')).toBeNull();
    expect(page.querySelectorAll('[data-soutenance]').length).toBe(1);
  });

  it('affiche la date et les heures telles quelles, quel que soit le fuseau du navigateur', () => {
    // Vitest tourne dans Node : changer TZ change le fuseau des objets Date qui suivent.
    const env = (globalThis as unknown as { process: { env: Record<string, string | undefined> } })
      .process.env;
    const avant = env['TZ'];
    const decalages = new Set<number>();
    try {
      for (const fuseau of ['America/Los_Angeles', 'Pacific/Kiritimati', 'Asia/Tokyo']) {
        env['TZ'] = fuseau;
        decalages.add(new Date(2027, 5, 14).getTimezoneOffset());
        TestBed.resetTestingModule();
        const page = ouvrir();
        repondre([soutenance({ heureDebut: '23:00:00', heureFin: '23:59:00' })]);
        const carte = page.querySelector('[data-soutenance]')!;
        expect(carte.textContent, fuseau).toContain('lundi 14 juin 2027');
        expect(carte.textContent, fuseau).toContain('23:00 – 23:59');
        http.verify();
      }
      // Les trois fuseaux ont bien été appliqués : le test n'est pas vide.
      expect(decalages.size).toBe(3);
    } finally {
      if (avant === undefined) {
        delete env['TZ'];
      } else {
        env['TZ'] = avant;
      }
    }
  });

  it('se relit quand on ouvre sa notification alors que la page est déjà affichée', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'soutenances/mes-soutenances', component: MesSoutenances }]),
        { provide: LOCALE_ID, useValue: 'fr' },
        {
          provide: AuthService,
          useValue: { aLeRole: (role: string) => role === 'ETUDIANT', estConnecte: () => false },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const navigateur = await RouterTestingHarness.create('/soutenances/mes-soutenances');
    const page = navigateur.routeNativeElement!;
    const RESULTATS = '/api/soutenances/mes-resultats';
    const passee = { annee: '2025-2026', soutenances: [soutenance({ soutenanceId: 5 })] };

    // Un seul chargement à l'ouverture ; aucun résultat n'est encore publié.
    http.expectOne(URL).flush([soutenance()]);
    http.expectOne(PRECEDENTES).flush([passee]);
    navigateur.detectChanges();
    http.match(RESULTATS).forEach((r) => r.flush([]));
    navigateur.detectChanges();
    http.verify();
    expect(page.textContent).not.toContain('14,33');

    TestBed.inject(NotificationsService)
      .ouvrirNotification({
        id: 9,
        titre: 'Résultats publiés',
        message: 'Message',
        lien: '/soutenances/mes-soutenances',
        creeLe: '2026-12-29T10:00:00Z',
        lue: true,
      })
      .subscribe();
    await navigateur.fixture.whenStable();
    navigateur.detectChanges();

    http.expectOne(URL).flush([soutenance({ salle: 'Salle B' })]);
    http.expectOne(PRECEDENTES).flush([passee]);
    navigateur.detectChanges();
    http
      .match(RESULTATS)
      .forEach((r) => r.flush([11, 5].map((soutenanceId) => ({ ...RESULTAT, soutenanceId }))));
    navigateur.detectChanges();
    http.verify();
    expect(page.textContent).toContain('Salle B');
    // La soutenance de l'année et celle de l'année précédente relisent toutes deux leur résultat.
    expect(page.textContent?.match(/14,33/g)).toHaveLength(2);
  });
});
