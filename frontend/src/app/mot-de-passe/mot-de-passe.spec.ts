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

    saisir(el, 'input[type=email]', ' etudiant@insta.example ');
    soumettre(el);
    const req = http.expectOne('/api/auth/mot-de-passe-oublie');
    expect(req.request.body).toEqual({ email: 'etudiant@insta.example' });
    req.flush(null, { status: 202, statusText: 'Accepted' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('[role=status]')?.textContent).toContain('Si un compte actif correspond');
    expect(el.querySelector('input')).toBeNull();
    http.verify();
  });

  it('affiche exactement le même message pour un compte existant ou inconnu', async () => {
    const http = configurer();
    async function messagePour(adresse: string): Promise<string> {
      const fixture = TestBed.createComponent(MotDePasseOublie);
      fixture.detectChanges();
      const el: HTMLElement = fixture.nativeElement;
      saisir(el, 'input[type=email]', adresse);
      soumettre(el);
      // Le serveur répond 202 dans tous les cas (MotDePasseControllerTest).
      http.expectOne('/api/auth/mot-de-passe-oublie').flush(null, {
        status: 202,
        statusText: 'Accepted',
      });
      await fixture.whenStable();
      fixture.detectChanges();
      return el.querySelector('[role=status]')!.textContent!.replace(adresse, '<adresse>');
    }
    const existant = await messagePour('abdel.abakar@insta.example');
    const inconnu = await messagePour('personne@insta.example');
    expect(inconnu).toBe(existant);
    http.verify();
  });

  it('donne le focus au champ en erreur, puis au message si le serveur ne répond pas', async () => {
    const http = configurer();
    const fixture = TestBed.createComponent(MotDePasseOublie);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    document.body.append(el);
    soumettre(el);
    fixture.detectChanges();
    expect(document.activeElement?.getAttribute('formcontrolname')).toBe('email');

    saisir(el, 'input[type=email]', 'etudiant@insta.example');
    soumettre(el);
    http.expectOne('/api/auth/mot-de-passe-oublie').flush(null, {
      status: 0,
      statusText: 'Unknown Error',
    });
    await fixture.whenStable();
    expect(document.activeElement?.textContent).toContain('Le serveur ne répond pas.');
    el.remove();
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

  /** Message d'erreur affiché sous le champ Confirmation, s'il y en a un. */
  function erreurConfirmation(el: HTMLElement): string | null {
    const champ = el.querySelector('input[formcontrolname=confirmation]')!;
    return champ.closest('mat-form-field')!.querySelector('mat-error')?.textContent?.trim() ?? null;
  }

  it('refuse deux saisies différentes, avec l’erreur sous le champ Confirmation', () => {
    const { http, fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    saisir(el, 'input[formcontrolname=confirmation]', 'Abeche2026pfX');
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/auth/mot-de-passe');
    expect(erreurConfirmation(el)).toBe('Les deux saisies ne sont pas identiques.');
    const confirmation = el.querySelector('input[formcontrolname=confirmation]')!;
    expect(confirmation.getAttribute('aria-invalid')).toBe('true');
  });

  it('met à jour l’erreur de confirmation quand on modifie le premier champ', () => {
    const { fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    saisir(el, 'input[formcontrolname=confirmation]', 'Abeche2026pfe');
    fixture.detectChanges();
    expect(erreurConfirmation(el)).toBeNull();

    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfeX');
    fixture.detectChanges();
    expect(erreurConfirmation(el)).toBe('Les deux saisies ne sont pas identiques.');

    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    fixture.detectChanges();
    expect(erreurConfirmation(el)).toBeNull();
  });

  it('dit chaque règle respectée ou non par une icône et un texte, pas par la couleur seule', () => {
    const { fixture, el } = creer();
    saisir(el, 'input[formcontrolname=motDePasse]', 'motdepasse');
    fixture.detectChanges();
    const regles = el.querySelectorAll('.regles li');
    expect(regles[0].querySelector('mat-icon')?.textContent).toBe('check_circle');
    expect(regles[0].querySelector('.cdk-visually-hidden')?.textContent).toBe('respectée');
    expect(regles[1].querySelector('mat-icon')?.textContent).toBe('cancel');
    expect(regles[1].querySelector('.cdk-visually-hidden')?.textContent).toBe('non respectée');
    expect(regles[1].querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('donne le focus au premier champ en erreur', () => {
    const { fixture, el } = creer();
    document.body.append(el);
    saisir(el, 'input[formcontrolname=motDePasse]', 'Abeche2026pfe');
    soumettre(el);
    fixture.detectChanges();
    expect(document.activeElement?.getAttribute('formcontrolname')).toBe('confirmation');
    el.remove();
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
