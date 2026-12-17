import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';
import { MesJalons as Suivi } from './jalons.api';
import { joursAvant, MesJalons, refus, taille } from './mes-jalons';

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
        {
          id: 7,
          titre: "Supervision d'un réseau",
          etudiants: 'Ali Haggar et Fatimé Ahmat',
          livrables: [
            {
              id: 31,
              jalonId: 1,
              version: 2,
              nomFichier: 'cdc-v2.pdf',
              format: 'PDF',
              taille: 1_468_006,
              deposePar: 'Fatimé Ahmat',
              deposeLe: '2026-12-10T09:30:00Z',
              enRetard: true,
            },
            {
              id: 30,
              jalonId: 1,
              version: 1,
              nomFichier: 'cdc.pdf',
              format: 'PDF',
              taille: 800_000,
              deposePar: 'Ali Haggar',
              deposeLe: '2026-12-01T09:30:00Z',
              enRetard: false,
            },
          ],
        },
      ],
    },
  ],
};

describe('MesJalons', () => {
  let http: HttpTestingController;
  let dernier: ComponentFixture<MesJalons>;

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
    dernier = fixture;
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  it('montre à l’étudiant la prochaine échéance de sa filière', () => {
    const el = ouvrir('ETUDIANT', suivi);
    expect(el.textContent).toContain('Les échéances de votre projet');
    expect(el.textContent).toContain("Supervision d'un réseau");
    expect(el.textContent).not.toContain('Ali Haggar');
    const lignes = el.querySelectorAll('ol.jalons > li');
    expect(lignes.length).toBe(3);
    expect(lignes[0].textContent).toContain('cdc-v2.pdf');
    expect(lignes[0].textContent).toContain('v2 · 1,4 Mo');
    expect(lignes[0].textContent).toContain('par Fatimé Ahmat');
    expect(lignes[0].textContent).toContain('2 versions');
    expect(lignes[0].textContent).toContain('En retard');
    expect(lignes[0].textContent).toContain('Nouvelle version');
    expect(lignes[1].textContent).toContain('Aucun livrable déposé');
    expect(lignes[1].querySelector('button.deposer')?.textContent).toContain('Déposer');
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

  it('dépose un livrable et l’ajoute en tête des versions', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const champ = el.querySelectorAll<HTMLInputElement>('input[type=file]')[1];
    const pdf = new File(['%PDF-1.7'], 'conception.pdf', { type: 'application/pdf' });
    Object.defineProperty(champ, 'files', { value: [pdf] });
    champ.dispatchEvent(new Event('change'));
    const requete = http.expectOne('/api/livrables/jalons/2');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toBe(pdf);
    expect(requete.request.headers.get('Content-Type')).toBe('application/octet-stream');
    expect(requete.request.headers.get('X-Nom-Fichier')).toBe('conception.pdf');
    requete.flush({
      id: 40,
      jalonId: 2,
      version: 1,
      nomFichier: 'conception.pdf',
      format: 'PDF',
      taille: 8,
      deposePar: 'Ali Haggar',
      deposeLe: new Date().toISOString(),
      enRetard: false,
    });
    dernier.detectChanges();
    const ligne = el.querySelectorAll('ol.jalons > li')[1];
    expect(ligne.textContent).toContain('conception.pdf');
    expect(ligne.textContent).toContain('Nouvelle version');
  });

  it('refuse un fichier ni PDF ni ZIP sans l’envoyer', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const champ = el.querySelectorAll<HTMLInputElement>('input[type=file]')[1];
    Object.defineProperty(champ, 'files', { value: [new File(['x'], 'rapport.docx')] });
    champ.dispatchEvent(new Event('change'));
    http.expectNone('/api/livrables/jalons/2');
    expect(document.body.textContent).toContain('Seuls les fichiers PDF ou ZIP sont acceptés.');
  });

  it('télécharge la dernière version', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const lien = el.querySelector('button.fichier') as HTMLButtonElement;
    expect(lien.textContent).toContain('cdc-v2.pdf');
    expect(el.textContent).toContain("Supervision d'un réseau");
    expect(el.querySelector('button.deposer')).toBeNull();
    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    lien.click();
    const requete = http.expectOne('/api/livrables/31/fichier');
    expect(requete.request.responseType).toBe('blob');
    requete.flush(new Blob(['%PDF']));
  });

  it('déplie l’historique des versions et télécharge une version précédente', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const bouton = el.querySelector('button.historique') as HTMLButtonElement;
    expect(bouton.textContent).toContain('Historique (2 versions)');
    expect(bouton.getAttribute('aria-expanded')).toBe('false');
    expect(el.querySelector('table.versions')).toBeNull();

    bouton.click();
    dernier.detectChanges();
    expect(bouton.getAttribute('aria-expanded')).toBe('true');
    const table = el.querySelector('table.versions') as HTMLTableElement;
    expect(bouton.getAttribute('aria-controls')).toBe(table.id);
    const rangees = table.querySelectorAll('tbody tr');
    expect(rangees.length).toBe(2);
    expect(rangees[0].textContent).toContain('v2');
    expect(rangees[0].textContent).toContain('Fatimé Ahmat');
    expect(rangees[0].querySelector('.retard')).not.toBeNull();
    expect(rangees[1].textContent).toContain('v1');
    expect(rangees[1].textContent).toContain('cdc.pdf');
    expect(rangees[1].textContent).toContain('781 Ko');
    expect(rangees[1].querySelector('.retard')).toBeNull();
    expect(table.querySelector('button.supprimer')).toBeNull();

    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    (rangees[1].querySelector('button.fichier') as HTMLButtonElement).click();
    http.expectOne('/api/livrables/30/fichier').flush(new Blob(['%PDF']));

    bouton.click();
    dernier.detectChanges();
    expect(el.querySelector('table.versions')).toBeNull();
  });

  it('n’affiche pas d’historique pour une seule version', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const lignes = el.querySelectorAll('ol.jalons > li');
    expect(lignes[0].querySelector('button.historique')).not.toBeNull();
    expect(lignes[1].querySelector('button.historique')).toBeNull();
  });

  it('vérifie le fichier et affiche sa taille', () => {
    expect(refus(new File(['%PDF'], 'a.PDF'))).toBeNull();
    expect(refus(new File(['PK'], 'a.zip'))).toBeNull();
    expect(refus(new File(['x'], 'a.docx'))).toContain('PDF ou ZIP');
    expect(refus(new File([], 'a.pdf'))).toBe('Le fichier est vide.');
    const gros = new File(['x'], 'gros.pdf');
    Object.defineProperty(gros, 'size', { value: 20 * 1024 * 1024 + 1 });
    expect(refus(gros)).toBe('Le fichier dépasse 20 Mo.');
    expect(taille(500)).toBe('1 Ko');
    expect(taille(850 * 1024)).toBe('850 Ko');
    expect(taille(1_468_006)).toBe('1,4 Mo');
  });

  it('compte les jours avant une échéance', () => {
    const maintenant = new Date(2026, 11, 17, 23, 30);
    expect(joursAvant('2026-12-17', maintenant)).toBe(0);
    expect(joursAvant('2026-12-18', maintenant)).toBe(1);
    expect(joursAvant('2027-01-16', maintenant)).toBe(30);
  });
});
