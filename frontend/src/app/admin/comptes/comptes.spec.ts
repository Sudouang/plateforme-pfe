import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Compte } from './comptes.api';
import { Comptes } from './comptes';
import { Confirmation } from '../../commun/confirmation';
import { of } from 'rxjs';

const etudiant: Compte = {
  id: 2,
  nom: 'Mahamat',
  prenom: 'Abdel',
  email: 'a@insta.td',
  role: 'ETUDIANT',
  actif: true,
  dateCreation: '2026-12-14T10:00:00Z',
  matricule: 'GL-001',
  filiereId: 1,
  filiereNom: 'Génie logiciel',
  grade: null,
  departementId: null,
  departementNom: null,
  capaciteEncadrement: null,
  entreprise: null,
  fonction: null,
};
const moi: Compte = {
  ...etudiant,
  id: 1,
  nom: 'Admin',
  prenom: 'Chef',
  email: 'admin@insta.td',
  role: 'ADMINISTRATEUR',
  matricule: null,
  filiereId: null,
  filiereNom: null,
};

describe('Comptes', () => {
  let http: HttpTestingController;

  function creer() {
    sessionStorage.setItem(
      'pfe.session',
      JSON.stringify({
        jeton: 'j',
        expiration: new Date(Date.now() + 60_000).toISOString(),
        utilisateur: {
          id: 1,
          nom: 'Admin',
          prenom: 'Chef',
          email: 'admin@insta.td',
          role: 'ADMINISTRATEUR',
        },
      }),
    );
    TestBed.configureTestingModule({
      imports: [Comptes],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Comptes);
    fixture.detectChanges();
    return fixture;
  }

  function attendreRecherche(): TestRequest {
    return http.expectOne((r) => r.url === '/api/admin/utilisateurs');
  }

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  it('affiche les comptes avec leur rôle et leur profil', async () => {
    const fixture = creer();
    const externe: Compte = {
      ...moi,
      id: 3,
      role: 'ENCADRANT_EXTERNE',
      entreprise: 'Exemple Télécom SA',
      fonction: 'Chef de projet',
    };
    attendreRecherche().flush({ contenu: [moi, etudiant, externe], total: 3, page: 0, taille: 20 });
    await fixture.whenStable();
    fixture.detectChanges();
    const texte = fixture.nativeElement.textContent as string;
    expect(texte).toContain('Abdel Mahamat');
    expect(texte).toContain('Étudiant');
    expect(texte).toContain('GL-001 · Génie logiciel');
    expect(texte).toContain('Chef de projet · Exemple Télécom SA');
  });

  it("ne propose pas à l'administrateur de désactiver son propre compte", async () => {
    const fixture = creer();
    attendreRecherche().flush({ contenu: [moi, etudiant], total: 2, page: 0, taille: 20 });
    await fixture.whenStable();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('button[aria-label="Désactiver Chef Admin"]')).toBeNull();
    expect(el.querySelector('button[aria-label="Désactiver Abdel Mahamat"]')).not.toBeNull();
  });

  it('filtre par rôle en revenant à la première page', async () => {
    const fixture = creer();
    attendreRecherche().flush({ contenu: [], total: 0, page: 0, taille: 20 });
    await fixture.whenStable();

    (fixture.componentInstance as unknown as { filtrer(c: object): void }).filtrer({
      role: 'ENSEIGNANT',
    });
    const req = attendreRecherche();
    expect(req.request.params.get('role')).toBe('ENSEIGNANT');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.has('actif')).toBe(false);
    req.flush({ contenu: [], total: 0, page: 0, taille: 20 });
  });

  it("affiche l'erreur de l'API lors d'une désactivation refusée", async () => {
    const fixture = creer();
    const enseignant = {
      ...etudiant,
      id: 3,
      prenom: 'Ousmane',
      nom: 'Brahim',
      role: 'ENSEIGNANT' as const,
    };
    attendreRecherche().flush({ contenu: [enseignant], total: 1, page: 0, taille: 20 });
    await fixture.whenStable();
    fixture.detectChanges();

    const confirmation = vi
      .spyOn(Confirmation.prototype, 'demander')
      .mockReturnValueOnce(of(false))
      .mockReturnValueOnce(of(true));
    const bouton = fixture.nativeElement.querySelector(
      'button[aria-label="Désactiver Ousmane Brahim"]',
    ) as HTMLButtonElement;
    // Annuler ne désactive rien ; la désactivation part après confirmation (US-69).
    bouton.click();
    http.expectNone('/api/admin/utilisateurs/3/activation');
    bouton.click();
    expect(confirmation).toHaveBeenCalledTimes(2);
    expect(confirmation.mock.calls[0][0].message).toContain(
      'Désactiver le compte de Ousmane Brahim',
    );
    expect(confirmation.mock.calls[0][0].message).toContain('ne pourra plus se connecter');
    http
      .expectOne('/api/admin/utilisateurs/3/activation')
      .flush(
        { detail: 'Ce compte est responsable de : Génie logiciel.' },
        { status: 409, statusText: 'Conflict' },
      );
    await fixture.whenStable();
    expect(document.body.textContent).toContain('Ce compte est responsable de : Génie logiciel.');
  });

  it('trie les comptes sur le serveur et revient à la première page', async () => {
    const fixture = creer();
    const premiere = attendreRecherche();
    expect(premiere.request.params.get('tri')).toBe('nom');
    expect(premiere.request.params.get('sens')).toBe('asc');
    premiere.flush({ contenu: [etudiant], total: 60, page: 0, taille: 20 });
    await fixture.whenStable();
    const el: HTMLElement = fixture.nativeElement;
    const entete = (texte: string) =>
      Array.from(el.querySelectorAll<HTMLElement>('th.colonne-triable')).find((th) =>
        th.textContent?.includes(texte),
      )!;
    expect(entete('Nom').getAttribute('aria-sort')).toBe('ascending');
    expect(el.querySelectorAll('th.colonne-triable').length).toBe(4);

    entete('E-mail').querySelector('button')!.click();
    let requete = attendreRecherche();
    expect(requete.request.params.get('tri')).toBe('email');
    expect(requete.request.params.get('sens')).toBe('asc');
    expect(requete.request.params.get('page')).toBe('0');
    requete.flush({ contenu: [etudiant], total: 60, page: 0, taille: 20 });
    await fixture.whenStable();

    entete('E-mail').querySelector('button')!.click();
    requete = attendreRecherche();
    expect(requete.request.params.get('sens')).toBe('desc');
    requete.flush({ contenu: [etudiant], total: 60, page: 0, taille: 20 });
    await fixture.whenStable();
    expect(entete('E-mail').getAttribute('aria-sort')).toBe('descending');
    expect(entete('Nom').hasAttribute('aria-sort')).toBe(false);
  });

  it("renvoie le lien d'activation d'un compte actif", async () => {
    const fixture = creer();
    const inactif = { ...etudiant, id: 4, prenom: 'Zara', nom: 'Idriss', actif: false };
    attendreRecherche().flush({ contenu: [etudiant, inactif], total: 2, page: 0, taille: 20 });
    await fixture.whenStable();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    expect(
      el.querySelector('button[aria-label^="Renvoyer le lien d\'activation à Zara"]'),
    ).toBeNull();
    el.querySelector<HTMLButtonElement>(
      'button[aria-label="Renvoyer le lien d\'activation à Abdel Mahamat"]',
    )!.click();
    const req = http.expectOne('/api/admin/utilisateurs/2/invitation');
    expect(req.request.method).toBe('POST');
    req.flush(null, { status: 202, statusText: 'Accepted' });
    await fixture.whenStable();
    expect(document.body.textContent).toContain("Lien d'activation envoyé à a@insta.td.");
  });
});
