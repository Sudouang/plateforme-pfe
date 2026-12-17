import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { MesJalons as Suivi } from './jalons.api';
import { joursAvant, MesJalons } from './mes-jalons';

registerLocaleData(localeFr);

function dans(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() + n);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

const suivi: Suivi = {
  annee: '2026-2027',
  filieres: [
    {
      code: 'RT',
      nom: 'Réseaux et télécommunications',
      jalons: [
        { id: 1, nom: 'Cahier des charges', dateLimite: dans(-5), passe: true },
        { id: 2, nom: 'Conception', dateLimite: dans(12), passe: false },
        { id: 3, nom: 'Rapport final', dateLimite: dans(40), passe: false },
      ],
      projets: [
        { id: 7, titre: "Supervision d'un réseau", etudiants: 'Ali Haggar et Fatimé Ahmat' },
      ],
    },
  ],
};

describe('MesJalons', () => {
  let http: HttpTestingController;

  function ouvrir(role: string, s: Suivi) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: AuthService, useValue: { utilisateur: signal({ role }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(MesJalons);
    fixture.detectChanges();
    http.expectOne('/api/jalons/mes-jalons').flush(s);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  it('montre à l’étudiant la prochaine échéance de sa filière', () => {
    const el = ouvrir('ETUDIANT', suivi);
    expect(el.textContent).toContain('Les échéances de votre projet');
    expect(el.textContent).toContain("Supervision d'un réseau");
    expect(el.textContent).not.toContain('Ali Haggar');
    const lignes = el.querySelectorAll('ol.jalons li');
    expect(lignes.length).toBe(3);
    expect(lignes[0].classList).toContain('passe');
    expect(lignes[0].textContent).toContain('Date passée');
    expect(lignes[1].classList).toContain('prochain');
    expect(lignes[1].textContent).toContain('Prochaine échéance, dans 12 jours');
    expect(lignes[2].textContent).not.toContain('Prochaine');
  });

  it('montre à l’encadrant ses projets, et les filières sans jalons', () => {
    const el = ouvrir('ENSEIGNANT', {
      ...suivi,
      filieres: [{ code: 'GL', nom: 'Génie logiciel', jalons: [], projets: [] }, ...suivi.filieres],
    });
    expect(el.textContent).toContain('des projets que vous encadrez');
    expect(el.textContent).toContain('Ali Haggar et Fatimé Ahmat');
    expect(el.textContent).toContain("n'a pas encore fixé les jalons");
  });

  it('signale l’absence de projet ou de filière', () => {
    expect(ouvrir('ENCADRANT_EXTERNE', { annee: '2026-2027', filieres: [] }).textContent).toContain(
      "Vous n'encadrez aucun projet cette année.",
    );
  });

  it('compte les jours avant une échéance', () => {
    const maintenant = new Date(2026, 11, 17, 23, 30);
    expect(joursAvant('2026-12-17', maintenant)).toBe(0);
    expect(joursAvant('2026-12-18', maintenant)).toBe(1);
    expect(joursAvant('2027-01-16', maintenant)).toBe(30);
  });
});
