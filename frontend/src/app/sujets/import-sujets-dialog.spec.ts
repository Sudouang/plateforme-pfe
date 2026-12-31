import { HttpHeaders, HttpResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { ImportSujetsDialog } from './import-sujets-dialog';
import { SujetsAValider } from './sujets-a-valider';
import { nomDuFichier, RapportImportSujets } from './sujets.api';

const XLSX = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

const sujetLu = {
  ligne: 2,
  titre: 'Gestion des notes',
  encadrant: 'Ousmane Brahim',
  domaine: 'Génie logiciel',
  nbEtudiants: 2,
  filieres: ['GL', 'RT'],
  technologies: ['Java'],
};

/** Intercepte l'enregistrement du fichier par le navigateur. */
function espionnerEnregistrement() {
  const noms: string[] = [];
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
    this: HTMLAnchorElement,
  ) {
    noms.push(this.download);
  });
  URL.createObjectURL = vi.fn(() => 'blob:fichier');
  URL.revokeObjectURL = vi.fn();
  return noms;
}

function fichierRecu(nom: string): { headers: HttpHeaders } {
  return { headers: new HttpHeaders({ 'Content-Disposition': `attachment; filename="${nom}"` }) };
}

afterEach(() => vi.restoreAllMocks());

describe('nomDuFichier', () => {
  it('reprend le nom donné par le serveur, sinon le nom par défaut', () => {
    const avec = new HttpResponse<Blob>(fichierRecu('sujets-2025-2026.xlsx'));
    expect(nomDuFichier(avec, 'sujets.xlsx')).toBe('sujets-2025-2026.xlsx');
    expect(nomDuFichier(new HttpResponse<Blob>(), 'sujets.xlsx')).toBe('sujets.xlsx');
    const vide = new HttpResponse<Blob>({
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename=""' }),
    });
    expect(nomDuFichier(vide, 'sujets.xlsx')).toBe('sujets.xlsx');
  });
});

describe('ImportSujetsDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [ImportSujetsDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ImportSujetsDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  function choisirFichier(el: HTMLElement) {
    const champ = el.querySelector<HTMLInputElement>('input[type=file]')!;
    const fichier = new File(['PK'], 'sujets.xlsx', { type: XLSX });
    Object.defineProperty(champ, 'files', { value: [fichier], configurable: true });
    champ.dispatchEvent(new Event('change'));
  }

  function attendreImport(simulation: boolean) {
    const req = http.expectOne((r) => r.url === '/api/sujets/import');
    expect(req.request.params.get('simulation')).toBe(String(simulation));
    expect((req.request.body as FormData).get('fichier')).toBeInstanceOf(File);
    return req;
  }

  afterEach(() => http.verify());

  it('indique les colonnes attendues et accepte seulement les classeurs .xlsx', () => {
    const { el } = creer();
    expect(el.textContent).toContain('Encadrant (e-mail)');
    expect(el.textContent).toContain('Prérequis');
    expect(el.querySelector('input[type=file]')!.getAttribute('accept')).toContain('.xlsx');
  });

  it("affiche les lignes en erreur et ne propose pas d'importer", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    const rapport: RapportImportSujets = {
      lignes: 2,
      importe: false,
      sujets: [sujetLu],
      erreurs: [
        {
          ligne: 3,
          identite: 'Annuaire',
          messages: [
            "Aucun enseignant actif n'a l'adresse x@insta.td.",
            "Nombre d'étudiants manquant.",
          ],
        },
      ],
      comparaison: null,
    };
    attendreImport(true).flush(rapport);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(el.querySelector('[role=status]')?.textContent).toContain('1 en erreur');
    const lignes = el.querySelectorAll('table[aria-label="Lignes en erreur"] tbody tr');
    expect(lignes).toHaveLength(1);
    expect(lignes[0].textContent).toContain("Nombre d'étudiants manquant.");
    expect(el.textContent).toContain("Aucun sujet n'a été créé");
    expect(el.textContent).not.toContain('Importer et valider');
  });

  it("montre l'aperçu puis importe et se ferme avec le nombre de sujets créés", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    const apercu: RapportImportSujets = {
      lignes: 2,
      importe: false,
      sujets: [
        sujetLu,
        { ...sujetLu, ligne: 3, titre: 'Annuaire', nbEtudiants: 1, filieres: ['GL'] },
      ],
      erreurs: [],
      comparaison: [],
    };
    attendreImport(true).flush(apercu);
    await fixture.whenStable();
    fixture.detectChanges();

    const lignes = el.querySelectorAll('table[aria-label="Sujets à importer"] tbody tr');
    expect(lignes[0].textContent).toContain('GL, RT');
    expect(lignes[0].textContent).toContain('Binôme');
    expect(lignes[1].textContent).toContain('Seul');
    const bouton = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Importer et valider 2 sujets'),
    )!;
    bouton.click();
    attendreImport(false).flush({ ...apercu, importe: true });
    expect(fermer).toHaveBeenCalledWith(2);
  });

  it("affiche le motif d'un fichier refusé", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    attendreImport(true).flush(
      { detail: "Ce fichier n'est pas un classeur Excel lisible (.xlsx)." },
      { status: 400, statusText: 'Bad Request' },
    );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain(
      'pas un classeur Excel lisible',
    );
  });

  it('télécharge le modèle sous le nom donné par le serveur', () => {
    const noms = espionnerEnregistrement();
    const { el } = creer();
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Télécharger le modèle'))!
      .click();
    const req = http.expectOne('/api/sujets/import/modele');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['PK'], { type: XLSX }), fichierRecu('modele-import-sujets.xlsx'));
    expect(noms).toEqual(['modele-import-sujets.xlsx']);
  });
});

describe('SujetsAValider : fichiers du responsable', () => {
  let http: HttpTestingController;
  let ouvrir: ReturnType<typeof vi.fn>;

  function creer() {
    ouvrir = vi.fn(() => ({ afterClosed: () => of(3) }));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: MatDialog, useValue: { open: ouvrir } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(SujetsAValider);
    fixture.detectChanges();
    http.expectOne('/api/sujets/a-valider').flush([]);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  function bouton(el: HTMLElement, texte: string): HTMLButtonElement {
    return Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texte))!;
  }

  afterEach(() => http.verify());

  it('exporte le suivi Excel et désactive le bouton pendant la préparation', () => {
    const noms = espionnerEnregistrement();
    const { fixture, el } = creer();
    bouton(el, 'Exporter le suivi').click();
    fixture.detectChanges();
    expect(bouton(el, 'Exporter le suivi').disabled).toBe(true);
    http
      .expectOne('/api/sujets/export/excel')
      .flush(new Blob(['PK'], { type: XLSX }), fichierRecu('sujets-2025-2026.xlsx'));
    fixture.detectChanges();
    expect(noms).toEqual(['sujets-2025-2026.xlsx']);
    expect(bouton(el, 'Exporter le suivi').disabled).toBe(false);
  });

  it("affiche le motif quand le serveur refuse l'export", async () => {
    const { fixture, el } = creer();
    bouton(el, 'Catalogue PDF').click();
    const corps = JSON.stringify({ detail: "Vous n'êtes responsable d'aucune filière active." });
    http
      .expectOne('/api/sujets/export/pdf')
      .flush(new Blob([corps], { type: 'application/problem+json' }), {
        status: 409,
        statusText: 'Conflict',
      });
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(el.querySelector('[role=alert]')?.textContent).toContain(
        "responsable d'aucune filière active",
      );
    });
  });

  it("garde un message générique si l'erreur n'est pas lisible", async () => {
    const { fixture, el } = creer();
    bouton(el, 'Catalogue PDF').click();
    http.expectOne('/api/sujets/export/pdf').flush(new Blob(['<html>'], { type: 'text/html' }), {
      status: 502,
      statusText: 'Bad Gateway',
    });
    await vi.waitFor(() => {
      fixture.detectChanges();
      expect(el.querySelector('[role=alert]')?.textContent).toContain("L'opération a échoué.");
    });
  });

  it("ouvre l'import et annonce le nombre de sujets validés", () => {
    const { el } = creer();
    const annoncer = vi.spyOn(TestBed.inject(MatSnackBar), 'open');
    bouton(el, 'Importer des sujets').click();
    expect(ouvrir).toHaveBeenCalledWith(ImportSujetsDialog, { maxWidth: '95vw' });
    expect(annoncer).toHaveBeenCalledWith('3 sujets importés et validés.', 'OK', {
      duration: 5000,
    });
  });
});
