import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App, CLE_MENU_REDUIT } from './app';
import { Session } from './core/auth/auth.service';
import { FETCH } from './notifications/notifications.service';

const session: Session = {
  jeton: 'jeton',
  expiration: new Date(Date.now() + 3_600_000).toISOString(),
  utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.td', role: 'ETUDIANT' },
};

describe('App', () => {
  function creer() {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: FETCH, useValue: () => new Promise<Response>(() => undefined) },
      ],
    });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => {
    sessionStorage.clear();
    localStorage.clear();
  });

  it("n'affiche ni barre latérale ni barre du haut sans connexion", () => {
    const element = creer().nativeElement as HTMLElement;
    expect(element.querySelector('app-barre-laterale')).toBeNull();
    expect(element.querySelector('app-barre-superieure')).toBeNull();
  });

  it('affiche le menu du rôle et la barre du haut une fois connecté', () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session));
    const element = creer().nativeElement as HTMLElement;
    expect(element.querySelector('app-barre-laterale')?.textContent).toContain('Mes vœux');
    expect(element.querySelector('app-barre-superieure')).not.toBeNull();
  });

  it('réduit le menu et retient ce choix pour la visite suivante', () => {
    sessionStorage.setItem('pfe.session', JSON.stringify(session));
    let fixture = creer();
    const bouton = (fixture.nativeElement as HTMLElement).querySelector(
      '.reduire',
    ) as HTMLButtonElement;
    bouton.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-barre-laterale').classList).toContain(
      'reduite',
    );
    expect(localStorage.getItem(CLE_MENU_REDUIT)).toBe('oui');

    TestBed.resetTestingModule();
    fixture = creer();
    expect(fixture.nativeElement.querySelector('app-barre-laterale').classList).toContain(
      'reduite',
    );
  });
});
