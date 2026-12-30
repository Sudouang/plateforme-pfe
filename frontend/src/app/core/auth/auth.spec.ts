import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, UrlTree } from '@angular/router';
import { AuthService, Session } from './auth.service';
import { connecteGuard, roleGuard } from './guards';
import { jetonInterceptor } from './jeton.interceptor';

function session(expireDansMs = 3_600_000): Session {
  return {
    jeton: 'jeton-abc',
    expiration: new Date(Date.now() + expireDansMs).toISOString(),
    utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.td', role: 'ETUDIANT' },
  };
}

@Component({ template: '' })
class PageVide {}

describe('Authentification', () => {
  let http: HttpTestingController;
  let auth: AuthService;

  function configurer() {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'connexion', component: PageVide },
          { path: '**', component: PageVide },
        ]),
        provideHttpClient(withInterceptors([jetonInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  }

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  it('enregistre la session après une connexion réussie', () => {
    configurer();
    auth.connexion('  a@insta.td ', 'secret').subscribe();
    const req = http.expectOne('/api/auth/connexion');
    expect(req.request.body).toEqual({ email: 'a@insta.td', motDePasse: 'secret' });
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush(session());

    expect(auth.estConnecte()).toBe(true);
    expect(auth.utilisateur()?.prenom).toBe('Abdel');
    expect(sessionStorage.getItem('pfe.session')).toContain('jeton-abc');
  });

  it('ignore une session expirée au démarrage', () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session(-1000)));
    configurer();
    expect(auth.estConnecte()).toBe(false);
  });

  it("ajoute le jeton aux appels de l'API", () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session()));
    configurer();
    TestBed.inject(HttpClient).get('/api/auth/moi').subscribe();
    expect(http.expectOne('/api/auth/moi').request.headers.get('Authorization')).toBe(
      'Bearer jeton-abc',
    );
  });

  it('ferme la session et renvoie à la connexion sur une réponse 401', () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session()));
    configurer();
    const naviguer = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient)
      .get('/api/auth/moi')
      .subscribe({ error: () => undefined });
    http.expectOne('/api/auth/moi').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(auth.estConnecte()).toBe(false);
    expect(naviguer).toHaveBeenCalledWith(['/connexion'], { queryParams: { expiree: 1 } });
  });

  /** L'API refuse le jeton pour chaque adresse demandée, comme quand la session vient d'expirer. */
  async function expirer(...adresses: string[]): Promise<void> {
    const client = TestBed.inject(HttpClient);
    adresses.forEach((a) => client.get(a).subscribe({ error: () => undefined }));
    adresses.forEach((a) =>
      http.expectOne(a).flush(null, { status: 401, statusText: 'Unauthorized' }),
    );
    await new Promise((r) => setTimeout(r));
  }

  it('garde la page quittée, avec ses filtres, quand la session expire', async () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session()));
    configurer();
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/sujets?etat=SOUMIS&page=2');
    // Une page fait souvent plusieurs appels : tous reviennent refusés.
    await expirer('/api/sujets', '/api/filieres');

    const attendus = { expiree: '1', retour: '/sujets?etat=SOUMIS&page=2' };
    expect(router.parseUrl(router.url).queryParams).toEqual(attendus);

    // Un refus tardif, déjà sur la page de connexion, ne remplace pas la page à retrouver.
    await expirer('/api/notifications');
    expect(router.parseUrl(router.url).queryParams).toEqual(attendus);
  });

  it('retient la page que l’utilisateur était en train d’ouvrir', async () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session()));
    configurer();
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/sujets');
    void router.navigateByUrl('/jalons');
    await expirer('/api/sujets');
    expect(router.parseUrl(router.url).queryParams).toEqual({ expiree: '1', retour: '/jalons' });
  });

  it('le guard renvoie à la connexion sans session', () => {
    configurer();
    const resultat = TestBed.runInInjectionContext(() =>
      connecteGuard({} as never, { url: '/sujets' } as never),
    );
    expect((resultat as UrlTree).toString()).toBe('/connexion?retour=%2Fsujets');
  });

  it('le lien de l’e-mail d’un résultat garde « Mes soutenances » pour après la connexion (US-53)', () => {
    configurer();
    const resultat = TestBed.runInInjectionContext(() =>
      roleGuard('ETUDIANT')({} as never, { url: '/soutenances/mes-soutenances' } as never),
    );
    expect((resultat as UrlTree).queryParams).toEqual({ retour: '/soutenances/mes-soutenances' });
  });

  it('le guard de rôle refuse un rôle non autorisé', () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session()));
    configurer();
    const garde = roleGuard('ADMINISTRATEUR');
    const resultat = TestBed.runInInjectionContext(() =>
      garde({} as never, { url: '/admin' } as never),
    );
    expect((resultat as UrlTree).toString()).toBe('/');

    const autorise = roleGuard('ETUDIANT', 'ADMINISTRATEUR');
    expect(TestBed.runInInjectionContext(() => autorise({} as never, { url: '/x' } as never))).toBe(
      true,
    );
  });
});
