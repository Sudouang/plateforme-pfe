import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { NouveauMotDePasse } from './nouveau';
import { MotDePasseOublie } from './oublie';

function configurer(parametres: Record<string, string> = {}) {
  TestBed.configureTestingModule({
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
  return TestBed.inject(HttpTestingController);
}

function saisir(element: HTMLElement, selecteur: string, valeur: string) {
  const champ = element.querySelector<HTMLInputElement>(selecteur)!;
  champ.value = valeur;
  champ.dispatchEvent(new Event('input'));
  champ.dispatchEvent(new Event('blur'));
}

function soumettre(element: HTMLElement) {
  element.querySelector('form')!.dispatchEvent(new Event('submit'));
}

describe('MotDePasseOublie', () => {
  it("affiche le même message de confirmation quelle que soit l'adresse", async () => {
    const http = configurer();
    const fixture = TestBed.createComponent(MotDePasseOublie);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    saisir(el, 'input[type=email]', ' etudiant@insta.td ');
    soumettre(el);
    const req = http.expectOne('/api/auth/mot-de-passe-oublie');
    expect(req.request.body).toEqual({ email: 'etudiant@insta.td' });
    req.flush(null, { status: 202, statusText: 'Accepted' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('[role=status]')?.textContent).toContain('Si un compte actif correspond');
    expect(el.querySelector('input')).toBeNull();
    http.verify();
  });

  it("n'appelle pas l'API pour une adresse invalide", () => {
    const http = configurer();
    const fixture = TestBed.createComponent(MotDePasseOublie);
    fixture.detectChanges();
    saisir(fixture.nativeElement, 'input[type=email]', 'pas-une-adresse');
    soumettre(fixture.nativeElement);
    fixture.detectChanges();
    http.expectNone('/api/auth/mot-de-passe-oublie');
    expect(fixture.nativeElement.textContent).toContain('Adresse e-mail invalide.');
  });
});

describe('NouveauMotDePasse', () => {
  function creer(parametres: Record<string, string> = { jeton: 'abc123' }) {
    const http = configurer(parametres);
    const location = TestBed.inject(Location);
    const remplacement = vi.spyOn(location, 'replaceState');
    const fixture = TestBed.createComponent(NouveauMotDePasse);
    fixture.detectChanges();
    return { http, fixture, el: fixture.nativeElement as HTMLElement, remplacement };
  }

  it("retire le jeton de la barre d'adresse", () => {
    const { remplacement } = creer();
    expect(remplacement).toHaveBeenCalledWith('/mot-de-passe/nouveau');
  });

  it('signale un lien sans jeton', () => {
    const { el } = creer({});
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Ce lien est incomplet');
    expect(el.querySelector('input')).toBeNull();
  });

  it("refuse un mot de passe faible sans appeler l'API", () => {
    const { http, fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'motdepasse');
    saisir(el, 'input[formcontrolname=confirmation]', 'motdepasse');
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/auth/mot-de-passe');
    expect(el.textContent).toContain('ne respecte pas les règles');
    const regles = el.querySelectorAll('.regles li');
    expect(regles[0].classList).toContain('ok');
    expect(regles[1].classList).not.toContain('ok');
  });

  it('refuse deux saisies différentes', () => {
    const { http, fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    saisir(el, 'input[formcontrolname=confirmation]', 'Abeche2026pfX');
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/auth/mot-de-passe');
    expect(el.textContent).toContain('Les deux saisies ne sont pas identiques.');
  });

  it('enregistre puis renvoie vers la connexion', async () => {
    const { http, fixture, el } = creer();
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    saisir(el, 'input[formcontrolname=confirmation]', 'Abeche2026pfe');
    soumettre(el);
    const req = http.expectOne('/api/auth/mot-de-passe');
    expect(req.request.body).toEqual({ jeton: 'abc123', motDePasse: 'Abeche2026pfe' });
    req.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    expect(navigation).toHaveBeenCalledWith(['/connexion'], {
      queryParams: { 'mot-de-passe-defini': 1 },
    });
  });

  it('propose un nouveau lien quand celui-ci a expiré', async () => {
    const { http, fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    saisir(el, 'input[formcontrolname=confirmation]', 'Abeche2026pfe');
    soumettre(el);
    http.expectOne('/api/auth/mot-de-passe').flush(
      { detail: "Ce lien n'est plus valable. Demandez-en un nouveau." },
      { status: 400, statusText: 'Bad Request' },
    );
    await fixture.whenStable();
    fixture.detectChanges();
    const alerte = el.querySelector('[role=alert]')!;
    expect(alerte.textContent).toContain("Ce lien n'est plus valable.");
    expect(alerte.querySelector('a')?.getAttribute('href')).toBe('/mot-de-passe/oublie');
  });
});
