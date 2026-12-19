import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { MenuCompte } from './menu-compte';

@Component({ template: '' })
class Vide {}

describe('MenuCompte', () => {
  let fixture: ComponentFixture<MenuCompte>;
  let element: HTMLElement;

  beforeEach(() => {
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'jeton',
        expiration: new Date(Date.now() + 3_600_000).toISOString(),
        utilisateur: {
          id: 1,
          nom: 'Mahamat',
          prenom: 'Abdel',
          email: 'a@insta.td',
          role: 'ETUDIANT',
        },
      }),
    );
    TestBed.configureTestingModule({
      imports: [MenuCompte],
      providers: [provideRouter([{ path: '**', component: Vide }])],
    });
    fixture = TestBed.createComponent(MenuCompte);
    element = fixture.nativeElement;
    fixture.detectChanges();
  });

  afterEach(() => sessionStorage.clear());

  it("affiche l'avatar, le nom et le rôle", () => {
    expect(element.querySelector('.avatar')?.textContent).toBe('AM');
    expect(element.querySelector('.identite')?.textContent).toContain('Abdel Mahamat');
    expect(element.querySelector('.identite')?.textContent).toContain('Étudiant');
  });

  it('ouvre le profil et la déconnexion, qui ramène à la connexion', async () => {
    (element.querySelector('.compte') as HTMLButtonElement).click();
    fixture.detectChanges();
    const items = [...document.querySelectorAll<HTMLElement>('.mat-mdc-menu-item')];
    expect(items.map((i) => i.textContent?.trim())).toEqual([
      'personMon profil',
      'logoutSe déconnecter',
    ]);
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate');
    items[1].click();
    expect(TestBed.inject(AuthService).utilisateur()).toBeNull();
    expect(navigation).toHaveBeenCalledWith(['/connexion']);
  });
});
