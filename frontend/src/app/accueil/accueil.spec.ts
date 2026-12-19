import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Accueil } from './accueil';

describe('Accueil', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Accueil],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  it("montre son tableau de bord à l'étudiant, sans vérifier l'API", () => {
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: { id: 1, nom: 'Haggar', prenom: 'Ali', email: 'a@insta.td', role: 'ETUDIANT' },
      }),
    );
    const fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    http.expectNone('/actuator/health');
    http.expectOne('/api/tableau-de-bord/etudiant');
    expect(fixture.nativeElement.querySelector('app-tableau-etudiant')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('mat-card')).toBeNull();
  });

  it("montre son tableau de bord à l'encadrant, sans vérifier l'API", () => {
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: {
          id: 2,
          nom: 'Ahmat',
          prenom: 'Hawa',
          email: 'h@insta.td',
          role: 'ENSEIGNANT',
        },
      }),
    );
    const fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    http.expectNone('/actuator/health');
    http.expectOne('/api/tableau-de-bord/encadrant');
    expect(fixture.nativeElement.querySelector('app-tableau-encadrant')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('app-tableau-etudiant')).toBeNull();
    expect(fixture.nativeElement.querySelector('mat-card')).toBeNull();
  });

  it("montre son tableau de bord à l'administrateur, sans vérifier l'API", () => {
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: {
          id: 3,
          nom: 'Idriss',
          prenom: 'Saleh',
          email: 's@insta.td',
          role: 'ADMINISTRATEUR',
        },
      }),
    );
    const fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    http.expectNone('/actuator/health');
    http.expectOne('/api/tableau-de-bord/administrateur');
    expect(fixture.nativeElement.querySelector('app-tableau-administrateur')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('mat-card')).toBeNull();
  });

  it("affiche « API disponible » quand l'API répond UP", async () => {
    const fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    http.expectOne('/actuator/health').flush({ status: 'UP' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.etat').textContent).toContain('API disponible');
  });

  it("affiche « API indisponible » quand l'appel échoue", async () => {
    const fixture = TestBed.createComponent(Accueil);
    fixture.detectChanges();
    http
      .expectOne('/actuator/health')
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.etat').textContent).toContain('API indisponible');
  });
});
