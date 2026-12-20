import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { marge, maxVoeux, Statistiques } from './statistiques';
import { Charge, Domaine, Statistiques as Vue } from './statistiques.api';

function charge(c: Partial<Charge>): Charge {
  return {
    encadrantId: 1,
    nom: 'Hawa Ahmat',
    externe: false,
    projetsFiliere: 1,
    projets: 1,
    capacite: 3,
    depassement: false,
    ...c,
  };
}

const domaines: Domaine[] = [
  { nom: 'Réseaux', sujets: 2, voeux: 4, premiersVoeux: 2 },
  { nom: 'Sécurité', sujets: 1, voeux: 1, premiersVoeux: 1 },
  { nom: 'Développement web', sujets: 1, voeux: 0, premiersVoeux: 0 },
];

const vue: Vue = {
  annee: '2026-2027',
  filieres: [
    {
      id: 1,
      code: 'RT',
      nom: 'Réseaux et télécommunications',
      affectation: { etudiants: 5, affectes: 4, pourcentage: 80, projets: 3 },
      sujets: { soumis: 1, valides: 4, refuses: 1, pourvus: 3 },
      domaines,
      charges: [
        charge({ encadrantId: 1, projets: 3, capacite: 2, depassement: true }),
        charge({ encadrantId: 2, nom: 'Khalil Adoum', externe: true, capacite: null }),
        charge({ encadrantId: 3, nom: 'Moussa Mahamat', capacite: 3 }),
      ],
    },
    {
      id: 2,
      code: 'GL',
      nom: 'Génie logiciel',
      affectation: { etudiants: 0, affectes: 0, pourcentage: null, projets: 0 },
      sujets: { soumis: 0, valides: 0, refuses: 0, pourvus: 0 },
      domaines: [],
      charges: [],
    },
  ],
};

describe('Statistiques', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Statistiques>;

  function charger(v: Vue | null = vue): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Statistiques);
    fixture.detectChanges();
    const requete = http.expectOne('/api/statistiques');
    if (v) {
      requete.flush(v);
    } else {
      requete.flush(
        { detail: "Aucune année universitaire n'est active." },
        { status: 409, statusText: 'Conflict' },
      );
    }
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  it("montre le taux d'affectation et l'état des sujets", () => {
    const el = charger();
    expect(el.textContent).toContain('Année 2026-2027.');
    const rt = el.querySelector('section[aria-labelledby="titre-RT"]')!;
    const taux = rt.querySelector('.taux')!;
    expect(taux.querySelector('.valeur')?.textContent).toBe('80 %');
    expect(taux.querySelector('[role="progressbar"]')?.getAttribute('aria-valuenow')).toBe('80');
    expect(taux.textContent).toContain('4 étudiants sur 5 · 3 projets');
    const chiffres = Array.from(rt.querySelectorAll('app-carte-indicateur .valeur')).map(
      (s) => s.textContent,
    );
    expect(chiffres).toEqual(['80 %', '4', '1', '1']);
    expect(rt.textContent).toContain('dont 3 pourvus');
  });

  it('montre l’offre et la demande par domaine', () => {
    const el = charger();
    const lignes = el.querySelectorAll(
      'section[aria-labelledby="titre-RT"] table.domaines tbody tr',
    );
    expect(lignes.length).toBe(3);
    expect(lignes[0].querySelector('th')?.textContent?.trim()).toBe('Réseaux');
    expect((lignes[0].querySelector('.rempli') as HTMLElement).style.width).toBe('100%');
    expect((lignes[1].querySelector('.rempli') as HTMLElement).style.width).toBe('25%');
    expect(lignes[1].querySelector('.valeur')?.textContent).toBe('1');
  });

  it('signale le dépassement de capacité et l’encadrant externe', () => {
    const el = charger();
    const lignes = el.querySelectorAll('table.charges tbody tr');
    expect(lignes[0].classList).toContain('ligne-depassement');
    expect(lignes[0].querySelector('app-etiquette[data-etat="danger"]')?.textContent).toContain(
      'Dépassement de 1',
    );
    expect(lignes[1].textContent).toContain('Encadrant externe');
    expect(lignes[1].textContent).toContain('Pas de capacité fixée');
    expect(lignes[2].textContent).toContain('2 places libres');
  });

  it('montre une filière vide sans pourcentage', () => {
    const el = charger();
    const gl = el.querySelector('section[aria-labelledby="titre-GL"]')!;
    expect(gl.querySelector('.taux strong')?.textContent).toBe('—');
    expect(gl.querySelector('[role="progressbar"]')).toBeNull();
    expect(gl.textContent).toContain("Aucun sujet validé ni vœu pour l'instant.");
    expect(gl.textContent).toContain("Aucun projet n'est encore affecté dans cette filière.");
  });

  it("affiche l'erreur de l'API", () => {
    const el = charger(null);
    expect(el.querySelector('[role="alert"]')?.textContent).toContain(
      "Aucune année universitaire n'est active.",
    );
  });
});

describe('maxVoeux et marge', () => {
  it('rapporte les vœux au domaine le plus demandé, 0 sans aucun vœu', () => {
    expect(maxVoeux(domaines)).toBe(Math.max(...domaines.map((d) => d.voeux)));
    expect(maxVoeux([domaines[2]])).toBe(0);
    expect(maxVoeux([])).toBe(0);
  });

  it('dit ce qui reste à un encadrant', () => {
    expect(marge(charge({ projets: 3, capacite: 3 }))).toBe('Complet');
    expect(marge(charge({ projets: 2, capacite: 3 }))).toBe('1 place libre');
  });
});
