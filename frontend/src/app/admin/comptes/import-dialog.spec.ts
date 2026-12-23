import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { RapportImport } from './comptes.api';
import { ImportDialog } from './import-dialog';

const etudiant = {
  ligne: 2,
  nom: 'Haroun',
  prenom: 'Fatimé',
  email: 'f.haroun@insta.td',
  matricule: 'GL-2026-001',
  filiereId: 1,
  filiereCode: 'GL',
  filiereNom: 'Génie logiciel',
};

describe('ImportDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [ImportDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ImportDialog);
    fixture.detectChanges();
    http.expectOne('/api/admin/filieres').flush([
      { id: 1, code: 'GL', nom: 'Génie logiciel', actif: true },
      { id: 2, code: 'SI', nom: 'Systèmes', actif: false },
    ]);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  function choisirFichier(el: HTMLElement) {
    const champ = el.querySelector<HTMLInputElement>('input[type=file]')!;
    const fichier = new File(['nom;prenom'], 'etudiants.csv', { type: 'text/csv' });
    Object.defineProperty(champ, 'files', { value: [fichier], configurable: true });
    champ.dispatchEvent(new Event('change'));
  }

  function attendreImport(simulation: boolean) {
    const req = http.expectOne((r) => r.url === '/api/admin/utilisateurs/import');
    expect(req.request.params.get('simulation')).toBe(String(simulation));
    expect((req.request.body as FormData).get('fichier')).toBeInstanceOf(File);
    return req;
  }

  afterEach(() => http.verify());

  it('indique les colonnes attendues et les codes des filières actives', () => {
    const { el } = creer();
    expect(el.textContent).toContain('matricule');
    expect(el.textContent).toContain('(GL)');
  });

  it("affiche les lignes en erreur et ne propose pas d'importer", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    const rapport: RapportImport = {
      lignes: 3,
      importe: false,
      etudiants: [etudiant],
      erreurs: [
        { ligne: 3, identite: 'Zara Djibrine', messages: ['E-mail invalide : « zara ».'] },
        { ligne: 4, identite: '', messages: ['Nom manquant.', 'Prénom manquant.'] },
      ],
    };
    attendreImport(true).flush(rapport);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('[role=status]')?.textContent).toContain('2 en erreur');
    // Bilan en étiquettes avec texte et icône (US-69), tableaux qui défilent sur un écran étroit.
    expect(el.querySelector('.bilan app-etiquette.en-erreur')?.getAttribute('data-etat')).toBe(
      'danger',
    );
    expect(el.querySelector('.bilan app-etiquette.valides')?.textContent).toContain('1 valide');
    expect(el.querySelector('.defilement > table[aria-label="Lignes en erreur"]')).not.toBeNull();
    expect(el.querySelector('p.erreur mat-icon')?.getAttribute('aria-hidden')).toBe('true');
    const lignes = el.querySelectorAll('table[aria-label="Lignes en erreur"] tbody tr');
    expect(lignes).toHaveLength(2);
    expect(lignes[0].textContent).toContain('E-mail invalide');
    expect(lignes[1].textContent).toContain('—');
    expect(el.textContent).toContain("Aucun compte n'a été créé");
    expect(el.textContent).not.toContain('Importer 1');
  });

  it("importe après un aperçu sans erreur puis ferme avec le nombre d'étudiants", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    attendreImport(true).flush({ lignes: 1, importe: false, etudiants: [etudiant], erreurs: [] });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('table[aria-label="Étudiants à importer"]')?.textContent).toContain(
      'Génie logiciel',
    );

    const bouton = [...el.querySelectorAll('button')].find((b) =>
      b.textContent?.includes('Importer 1 étudiant'),
    )!;
    bouton.click();
    attendreImport(false).flush({ lignes: 1, importe: true, etudiants: [etudiant], erreurs: [] });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalledWith(1);
  });

  it('affiche le refus du fichier entier', async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    attendreImport(true).flush(
      { detail: 'Colonne introuvable : matricule.' },
      { status: 400, statusText: 'Bad Request' },
    );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain(
      'Colonne introuvable : matricule.',
    );
  });
});
