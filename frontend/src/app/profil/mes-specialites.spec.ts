import { LiveAnnouncer } from '@angular/cdk/a11y';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { cleSpecialite, MesSpecialites, SPECIALITES_MAX } from './mes-specialites';
import { Profil } from './profil.api';

const hawa: Profil = {
  id: 127,
  nom: 'Ahmat',
  prenom: 'Hawa',
  email: 'hawa.ahmat@insta.example',
  role: 'ENSEIGNANT',
  courrielsSecondaires: true,
  specialites: ['Réseaux'],
};

describe('MesSpecialites', () => {
  let fixture: ComponentFixture<MesSpecialites>;
  let http: HttpTestingController;
  let annonces: string[];

  function creer(
    initiales: string[],
    domaines: string[] = ['Génie logiciel', 'Réseaux', 'Énergie solaire'],
  ) {
    annonces = [];
    TestBed.configureTestingModule({
      imports: [MesSpecialites],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LiveAnnouncer, useValue: { announce: (m: string) => annonces.push(m) } },
      ],
    });
    fixture = TestBed.createComponent(MesSpecialites);
    fixture.componentRef.setInput('initiales', initiales);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('/api/profil/specialites/suggestions').flush(domaines);
    fixture.detectChanges();
  }

  afterEach(() => http?.verify());

  const el = (): HTMLElement => fixture.nativeElement;
  const champ = (): HTMLInputElement => el().querySelector('input')!;
  const pastilles = (): string[] =>
    Array.from(el().querySelectorAll('.specialites .libelle')).map((s) => s.textContent!.trim());
  const bouton = (texte: string): HTMLButtonElement =>
    Array.from(el().querySelectorAll('button')).find((b) => b.textContent!.includes(texte))!;

  function saisir(texte: string) {
    champ().value = texte;
    champ().dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function entree() {
    champ().dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    fixture.detectChanges();
  }

  it('compare les spécialités sans majuscules, accents ni espaces en trop', () => {
    expect(cleSpecialite('  Énergie   Solaire ')).toBe('energie solaire');
  });

  it('ajoute une spécialité avec Entrée, l’annonce puis l’enregistre', () => {
    creer(['Réseaux']);
    expect(pastilles()).toEqual(['Réseaux']);
    expect(bouton('Enregistrer').disabled).toBe(true);

    saisir('  Sécurité   informatique ');
    entree();
    expect(pastilles()).toEqual(['Réseaux', 'Sécurité informatique']);
    expect(champ().value).toBe('');
    expect(annonces).toContain('Sécurité informatique ajoutée. 2 sur 10.');
    expect(el().textContent).toContain('Modifications non enregistrées');

    let emis: Profil | undefined;
    fixture.componentInstance.enregistrees.subscribe((p) => (emis = p));
    bouton('Enregistrer').click();
    const req = http.expectOne({ method: 'PUT', url: '/api/profil/specialites' });
    expect(req.request.body).toEqual({ specialites: ['Réseaux', 'Sécurité informatique'] });
    const reponse = { ...hawa, specialites: ['Réseaux', 'Sécurité informatique'] };
    req.flush(reponse);
    fixture.detectChanges();
    expect(emis).toEqual(reponse);
    expect(el().querySelector('[role="status"]')!.textContent).toContain(
      'Spécialités enregistrées.',
    );
  });

  it('propose les domaines des sujets qui ne sont pas déjà dans la liste', () => {
    creer(['Réseaux']);
    saisir('e');
    const composant = fixture.componentInstance as unknown as { suggestions: () => string[] };
    expect(composant.suggestions()).toEqual(['Génie logiciel', 'Énergie solaire']);
    saisir('energie');
    expect(composant.suggestions()).toEqual(['Énergie solaire']);
  });

  it('refuse un doublon aux accents près, sans rien ajouter', () => {
    creer(['Réseaux']);
    saisir('reseaux');
    bouton('Ajouter').click();
    fixture.detectChanges();
    expect(pastilles()).toEqual(['Réseaux']);
    expect(el().querySelector('[role="alert"]')!.textContent).toContain(
      '« reseaux » est déjà dans la liste.',
    );
  });

  it('retire une spécialité au clavier, l’annonce et rend le focus au champ', () => {
    creer(['Réseaux', 'Génie logiciel']);
    el().querySelector<HTMLButtonElement>('button[aria-label="Retirer Réseaux"]')!.click();
    fixture.detectChanges();
    expect(pastilles()).toEqual(['Génie logiciel']);
    expect(annonces).toContain('Réseaux retirée.');
    expect(document.activeElement).toBe(champ());
  });

  it('bloque la saisie à dix spécialités', () => {
    creer(Array.from({ length: SPECIALITES_MAX }, (_, i) => `Domaine ${i + 1}`));
    expect(champ().disabled).toBe(true);
    expect(bouton('Ajouter').disabled).toBe(true);
    expect(el().textContent).toContain('10 sur 10');
  });

  it('affiche le message du serveur si l’enregistrement échoue', () => {
    creer([]);
    expect(el().textContent).toContain('Aucune spécialité saisie.');
    saisir('Réseaux');
    entree();
    bouton('Enregistrer').click();
    http
      .expectOne('/api/profil/specialites')
      .flush(
        { detail: 'Vous pouvez saisir 10 spécialités au plus.' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();
    expect(el().querySelector('[role="alert"]')!.textContent).toContain('10 spécialités au plus');
    expect(bouton('Enregistrer').disabled).toBe(false);
  });

  it('laisse la saisie libre si les suggestions ne se chargent pas', () => {
    annonces = [];
    TestBed.configureTestingModule({
      imports: [MesSpecialites],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(MesSpecialites);
    fixture.componentRef.setInput('initiales', []);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http
      .expectOne('/api/profil/specialites/suggestions')
      .flush(null, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(el().querySelector('[role="alert"]')).toBeNull();
    expect(champ().disabled).toBe(false);
  });
});
