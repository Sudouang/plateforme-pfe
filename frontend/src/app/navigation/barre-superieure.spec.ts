import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AnneeActive } from '../core/annee/annee-active.service';
import { FETCH } from '../notifications/notifications.service';
import { BarreSuperieure } from './barre-superieure';

@Component({ template: '' })
class Vide {}

function connecter(role: string): void {
  sessionStorage.setItem(
    'pfe.session',
    JSON.stringify({
      jeton: 'jeton',
      expiration: new Date(Date.now() + 3_600_000).toISOString(),
      utilisateur: { id: 1, nom: 'Mahamat', prenom: 'Abdel', email: 'a@insta.td', role },
    }),
  );
}

describe('BarreSuperieure', () => {
  let fixture: ComponentFixture<BarreSuperieure>;
  let element: HTMLElement;

  function creer(role = 'RESPONSABLE') {
    connecter(role);
    TestBed.configureTestingModule({
      imports: [BarreSuperieure],
      providers: [
        provideRouter([
          { path: '', component: Vide, title: 'Accueil – Plateforme PFE' },
          {
            path: 'jalons/filieres',
            component: Vide,
            title: 'Jalons par filière – Plateforme PFE',
          },
          { path: 'sujets/nouveau', component: Vide, title: 'Proposer un sujet – Plateforme PFE' },
          { path: 'sujets/:id', component: Vide, title: 'Sujet – Plateforme PFE' },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: FETCH, useValue: () => new Promise<Response>(() => undefined) },
      ],
    });
    fixture = TestBed.createComponent(BarreSuperieure);
    element = fixture.nativeElement;
  }

  async function aller(url: string) {
    await TestBed.inject(Router).navigateByUrl(url);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function fil(): string[] {
    return [...element.querySelectorAll('.fil li')].map((li) =>
      (li.querySelector('a, span')?.textContent ?? '').trim(),
    );
  }

  afterEach(() => sessionStorage.clear());

  it("montre la rubrique et la page dans le fil d'Ariane", async () => {
    creer();
    await aller('/jalons/filieres');
    expect(fil()).toEqual(['Campagne', 'Jalons par filière']);
    expect(element.querySelector('.fil [aria-current="page"]')?.textContent).toContain(
      'Jalons par filière',
    );
  });

  it("ajoute le titre d'une sous-page, avec un lien vers son entrée", async () => {
    creer('ENSEIGNANT');
    await aller('/sujets/nouveau');
    expect(fil()).toEqual(['Espace PFE', 'Mes sujets', 'Proposer un sujet']);
    expect(element.querySelector('.fil a')?.getAttribute('href')).toBe('/sujets');
  });

  it('se limite au titre pour une page hors du menu', async () => {
    creer('ETUDIANT');
    await aller('/sujets/4');
    expect(fil()).toEqual(['Sujet']);
  });

  it("affiche l'année active et les initiales en attendant le menu du compte", async () => {
    creer();
    TestBed.inject(AnneeActive).charger();
    TestBed.inject(HttpTestingController).expectOne('/api/annees/active').flush({
      id: 1,
      libelle: '2025-2026',
      dateDebut: '2025-10-01',
      dateFin: '2026-07-31',
      active: true,
    });
    await aller('/');
    expect(element.querySelector('.annee')?.textContent).toContain('2025-2026');
    expect(fil()).toEqual(['Espace PFE', 'Tableau de bord']);
  });

  it('propose le bouton du menu seulement sur mobile', async () => {
    creer();
    await aller('/');
    expect(element.querySelector('[aria-label="Ouvrir le menu"]')).toBeNull();
    let ouvertures = 0;
    fixture.componentInstance.ouvrirMenu.subscribe(() => ouvertures++);
    fixture.componentRef.setInput('mobile', true);
    fixture.detectChanges();
    (element.querySelector('[aria-label="Ouvrir le menu"]') as HTMLButtonElement).click();
    expect(ouvertures).toBe(1);
  });
});
