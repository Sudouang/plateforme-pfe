import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AnneeActive } from '../core/annee/annee-active.service';
import { Role } from '../core/auth/auth.service';
import { connecteGuard, roleGuard } from '../core/auth/guards';
import { Connexion } from './connexion';

@Component({ template: '' })
class PageVide {}

describe('Connexion', () => {
  let http: HttpTestingController;

  function creer(parametres: Record<string, string> = {}) {
    TestBed.configureTestingModule({
      imports: [Connexion],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap(parametres) } },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Connexion);
    fixture.detectChanges();
    return fixture;
  }

  function saisir(element: HTMLElement, selecteur: string, valeur: string) {
    const champ = element.querySelector<HTMLInputElement>(selecteur)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  function seConnecter(el: HTMLElement, role: Role) {
    saisir(el, 'input[type=email]', 'a@insta.example');
    saisir(el, 'input[formcontrolname=motDePasse]', 'bon');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/connexion').flush({
      jeton: 'j',
      expiration: new Date(Date.now() + 60_000).toISOString(),
      utilisateur: { id: 1, nom: 'M', prenom: 'A', email: 'a@insta.example', role },
    });
  }

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  it("n'appelle pas l'API si le formulaire est vide", () => {
    const fixture = creer();
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    http.expectNone('/api/auth/connexion');
    expect(fixture.nativeElement.textContent).toContain('Saisissez votre adresse e-mail.');
  });

  it("affiche l'erreur renvoyée pour de mauvais identifiants", async () => {
    const fixture = creer();
    const el: HTMLElement = fixture.nativeElement;
    saisir(el, 'input[type=email]', 'a@insta.example');
    saisir(el, 'input[formcontrolname=motDePasse]', 'faux');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/connexion').flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain(
      'E-mail ou mot de passe incorrect.',
    );
  });

  it('place le formulaire dans le cadre commun, avec un seul titre h1 (US-65)', () => {
    const el: HTMLElement = creer().nativeElement;
    expect(el.querySelector('app-cadre-connexion main form')).not.toBeNull();
    const titres = el.querySelectorAll('h1');
    expect(titres).toHaveLength(1);
    expect(titres[0].textContent).toBe('Connexion');
  });

  it('donne le focus au premier champ en erreur, au clavier comme à la souris (US-65)', () => {
    const fixture = creer();
    const el: HTMLElement = fixture.nativeElement;
    document.body.append(el);
    saisir(el, 'input[type=email]', 'etudiant@insta.example');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    http.expectNone('/api/auth/connexion');
    expect(document.activeElement?.getAttribute('formcontrolname')).toBe('motDePasse');
    expect(el.querySelector('mat-error')?.textContent).toContain('Saisissez votre mot de passe.');
    el.remove();
  });

  it('donne le focus au message du serveur quand la connexion est refusée (US-65)', async () => {
    const fixture = creer();
    const el: HTMLElement = fixture.nativeElement;
    document.body.append(el);
    saisir(el, 'input[type=email]', 'a@insta.example');
    saisir(el, 'input[formcontrolname=motDePasse]', 'faux');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectOne('/api/auth/connexion').flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    expect(document.activeElement?.getAttribute('role')).toBe('alert');
    expect(document.activeElement?.textContent).toContain('E-mail ou mot de passe incorrect.');
    el.remove();
  });

  it('annonce la connexion en cours dans le bouton, désactivé (US-64)', async () => {
    const fixture = creer();
    const el: HTMLElement = fixture.nativeElement;
    saisir(el, 'input[type=email]', 'a@insta.example');
    saisir(el, 'input[formcontrolname=motDePasse]', 'secret');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    const bouton = el.querySelector<HTMLButtonElement>('button.valider')!;
    expect(bouton.disabled).toBe(true);
    expect(bouton.querySelector('app-chargement[role=status]')?.textContent).toContain(
      'Connexion en cours…',
    );
    http.expectOne('/api/auth/connexion').flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(bouton.querySelector('app-chargement')).toBeNull();
    expect(bouton.textContent).toContain('Se connecter');
  });

  it('revient à la page demandée après la connexion, si elle est interne', async () => {
    const fixture = creer({ retour: '/sujets' });
    const naviguer = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    seConnecter(fixture.nativeElement, 'ETUDIANT');
    expect(naviguer).toHaveBeenCalledWith('/sujets');
  });

  it.each([
    '//site-malveillant.example',
    '/\\site-malveillant.example',
    '/\t/site-malveillant.example',
    '/.//site-malveillant.example',
    'https://site-malveillant.example/sujets',
    'javascript:alert(1)',
    'sujets',
    '',
  ])('ignore une adresse de retour externe ou invalide : %j', (retour) => {
    const fixture = creer({ retour });
    const naviguer = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    seConnecter(fixture.nativeElement, 'ETUDIANT');
    expect(naviguer).toHaveBeenCalledWith('/');
  });

  it.each<[Role, string]>([
    ['ADMINISTRATEUR', '/admin/journal?page=2'],
    ['ETUDIANT', '/'],
  ])('après la connexion, la page demandée reste soumise au rôle : %s → %s', async (role, url) => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'connexion', component: Connexion },
          {
            path: 'admin/journal',
            component: PageVide,
            canActivate: [roleGuard('ADMINISTRATEUR')],
          },
          { path: '', component: PageVide, canActivate: [connecteGuard] },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const navigateur = await RouterTestingHarness.create(
      '/connexion?expiree=1&retour=%2Fadmin%2Fjournal%3Fpage%3D2',
    );
    seConnecter(navigateur.routeNativeElement!, role);
    await navigateur.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe(url);
  });

  it("affiche l'année universitaire active, ou rien s'il n'y en a pas", async () => {
    const fixture = creer();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.annee')).toBeNull();
    TestBed.inject(AnneeActive).charger();
    http.expectOne('/api/annees/active').flush({
      id: 1,
      libelle: '2025-2026',
      dateDebut: '2025-10-01',
      dateFin: '2026-07-31',
      active: true,
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('.annee')?.textContent).toContain('Année universitaire 2025-2026');
  });
});
