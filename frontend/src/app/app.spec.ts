import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import {
  ComponentFixture,
  DeferBlockBehavior,
  DeferBlockState,
  TestBed,
} from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { FETCH } from './commun/fetch';
import { AuthService, Role, Session } from './core/auth/auth.service';
import { CLE_MENU_REDUIT } from './navigation/menu-reduit';

const session = (role: Role): Session => ({
  jeton: `jeton-${role}`,
  expiration: new Date(Date.now() + 3_600_000).toISOString(),
  utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.example', role },
});

@Component({ template: 'Page affichée' })
class Page {}

describe('App', () => {
  const flux = vi.fn();
  let fixture: ComponentFixture<App>;

  async function creer(deferBlockBehavior = DeferBlockBehavior.Playthrough): Promise<HTMLElement> {
    flux.mockReset().mockImplementation(() => new Promise<Response>(() => undefined));
    TestBed.configureTestingModule({
      deferBlockBehavior,
      providers: [
        provideRouter([{ path: '**', component: Page }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: FETCH, useValue: flux },
      ],
    });
    fixture = TestBed.createComponent(App);
    await stabiliser();
    return fixture.nativeElement as HTMLElement;
  }

  async function stabiliser(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const connecter = (role: Role) =>
    sessionStorage.setItem('pfe.session', JSON.stringify(session(role)));

  afterEach(() => {
    sessionStorage.clear();
    localStorage.clear();
  });

  it("n'affiche ni menu, ni barre du haut, ni place réservée sans connexion", async () => {
    const element = await creer();
    expect(element.querySelector('app-coquille, app-cadre')).toBeNull();
    expect(element.querySelector('router-outlet')).not.toBeNull();
  });

  it('affiche le menu du rôle et la barre du haut une fois connecté', async () => {
    connecter('ETUDIANT');
    const element = await creer();
    expect(element.querySelector('app-barre-laterale')?.textContent).toContain('Mes vœux');
    expect(element.querySelector('app-barre-superieure')).not.toBeNull();
    expect(element.querySelector('app-cadre')).toBeNull();
  });

  it('réduit le menu et retient ce choix pour la visite suivante', async () => {
    connecter('ETUDIANT');
    let element = await creer();
    element.querySelector<HTMLButtonElement>('.reduire')!.click();
    fixture.detectChanges();
    expect(element.querySelector('app-barre-laterale')!.classList).toContain('reduite');
    expect(localStorage.getItem(CLE_MENU_REDUIT)).toBe('oui');

    TestBed.resetTestingModule();
    element = await creer();
    expect(element.querySelector('app-barre-laterale')!.classList).toContain('reduite');
    element.querySelector<HTMLButtonElement>('.reduire')!.click();
    expect(localStorage.getItem(CLE_MENU_REDUIT)).toBe('non');
  });

  it('réserve la place du menu, à la largeur choisie, sans aucune entrée en attendant', async () => {
    connecter('ETUDIANT');
    localStorage.setItem(CLE_MENU_REDUIT, 'oui');
    const element = await creer(DeferBlockBehavior.Manual);
    const [bloc] = await fixture.getDeferBlocks();
    await bloc.render(DeferBlockState.Placeholder);
    const cadre = element.querySelector('app-cadre')!;
    expect(cadre.querySelector('.laterale')!.classList).toContain('reduite');
    expect(cadre.textContent).toBe('');

    await bloc.render(DeferBlockState.Loading);
    expect(element.querySelector('app-cadre [role="status"]')?.textContent).toBe('Chargement…');
    await bloc.render(DeferBlockState.Error);
    expect(element.querySelector('app-cadre [role="alert"]')?.textContent).toContain('réessayez');
    expect(element.querySelector('.laterale a')).toBeNull();
  });

  it("ne montre jamais le menu de l'ancien rôle et n'ouvre qu'un flux par session", async () => {
    connecter('ADMINISTRATEUR');
    const element = await creer();
    const vus: string[] = [];
    const observateur = new MutationObserver(() => vus.push(element.textContent ?? ''));
    observateur.observe(element, { childList: true, subtree: true });
    expect(element.textContent).toContain('Comptes');

    const auth = TestBed.inject(AuthService);
    auth.deconnexion();
    await stabiliser();
    expect(element.querySelector('app-coquille')).toBeNull();
    vus.length = 0;

    auth.connexion('a@insta.example', 'x').subscribe();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/connexion')
      .flush(session('ETUDIANT'));
    await stabiliser();
    observateur.disconnect();
    expect(element.textContent).toContain('Mes vœux');
    expect(vus.length).toBeGreaterThan(0);
    expect(vus.filter((t) => t.includes('Comptes'))).toEqual([]);
  });
});
