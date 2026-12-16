import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { RapportMoyennes } from './affectation.api';
import { ImportMoyennesDialog } from './import-moyennes-dialog';

registerLocaleData(localeFr);

describe('ImportMoyennesDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer() {
    fermer = vi.fn();
    TestBed.configureTestingModule({
      imports: [ImportMoyennesDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: { filiereId: 3, code: 'GL' } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ImportMoyennesDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  function choisirFichier(el: HTMLElement) {
    const champ = el.querySelector<HTMLInputElement>('input[type=file]')!;
    const fichier = new File(['matricule;moyenne'], 'moyennes.csv', { type: 'text/csv' });
    Object.defineProperty(champ, 'files', { value: [fichier], configurable: true });
    champ.dispatchEvent(new Event('change'));
  }

  function attendreImport(simulation: boolean) {
    const req = http.expectOne((r) => r.url === '/api/moyennes/3/import');
    expect(req.request.params.get('simulation')).toBe(String(simulation));
    expect((req.request.body as FormData).get('fichier')).toBeInstanceOf(File);
    return req;
  }

  afterEach(() => http.verify());

  it('analyse le fichier, montre les moyennes remplacées puis importe', async () => {
    const { fixture, el } = creer();
    expect(el.textContent).toContain('Importer les moyennes de GL');
    choisirFichier(el);
    const rapport: RapportMoyennes = {
      lignes: 2,
      importe: false,
      moyennes: [
        { ligne: 2, matricule: 'GL-001', etudiant: 'Fatimé Haroun', moyenne: 15.75, ancienne: 10 },
        { ligne: 3, matricule: 'GL-002', etudiant: 'Issa Abakar', moyenne: 12, ancienne: null },
      ],
      erreurs: [],
    };
    attendreImport(true).flush(rapport);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.textContent).toContain('15,75');
    expect(el.textContent).toContain('10,00');
    const importer = [...el.querySelectorAll('button')].find((b) =>
      b.textContent!.includes('Importer 2 moyennes'),
    )!;
    importer.click();
    attendreImport(false).flush({ ...rapport, importe: true });
    expect(fermer).toHaveBeenCalledWith(2);
  });

  it("affiche les lignes en erreur et ne propose pas d'importer", async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    attendreImport(true).flush({
      lignes: 1,
      importe: false,
      moyennes: [],
      erreurs: [
        {
          ligne: 2,
          identite: 'RT-001',
          messages: ["Aucun étudiant de GL n'a le matricule RT-001."],
        },
      ],
    } satisfies RapportMoyennes);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.textContent).toContain('Aucune moyenne n');
    expect(el.textContent).toContain('RT-001');
    expect(
      [...el.querySelectorAll('button')].some((b) => b.textContent!.includes('Importer 0')),
    ).toBe(false);
  });

  it('affiche le refus du fichier', async () => {
    const { fixture, el } = creer();
    choisirFichier(el);
    attendreImport(true).flush(
      { detail: 'Colonne introuvable : moyenne.' },
      { status: 400, statusText: 'Bad Request' },
    );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('Colonne introuvable');
  });
});
