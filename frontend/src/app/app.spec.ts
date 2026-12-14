import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { Session } from './core/auth/auth.service';

const session: Session = {
  jeton: 'jeton',
  expiration: new Date(Date.now() + 3_600_000).toISOString(),
  utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.td', role: 'ETUDIANT' },
};

describe('App', () => {
  function creer() {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  afterEach(() => sessionStorage.clear());

  it("n'affiche pas la barre d'en-tête sans connexion", () => {
    expect(creer().querySelector('mat-toolbar')).toBeNull();
  });

  it("affiche la plateforme, le rôle et le nom une fois connecté", () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session));
    const texte = creer().querySelector('mat-toolbar')?.textContent ?? '';
    expect(texte).toContain('Plateforme PFE – INSTA');
    expect(texte).toContain('Étudiant');
    expect(texte).toContain('Abdel Mahamat');
  });
});
