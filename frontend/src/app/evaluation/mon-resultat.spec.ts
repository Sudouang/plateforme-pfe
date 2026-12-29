import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ResultatEtudiant } from './mes-resultats.api';
import { MonResultat } from './mon-resultat';

registerLocaleData(localeFr);

const URL = '/api/soutenances/mes-resultats';

const RESULTAT: ResultatEtudiant = {
  soutenanceId: 11,
  noteFinale: 14.33,
  publieLe: '2026-12-29T10:00:00Z',
  criteres: [
    { libelle: 'Travail réalisé', ponderation: 30, moyenne: 14.83 },
    { libelle: 'Rapport écrit', ponderation: 40, moyenne: 16.25 },
    { libelle: 'Présentation orale', ponderation: 30, moyenne: 12 },
  ],
};

describe('MonResultat', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<MonResultat>;
  let bloc: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [MonResultat],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MonResultat);
    fixture.componentRef.setInput('soutenanceId', 11);
    fixture.detectChanges();
    bloc = fixture.nativeElement as HTMLElement;
    document.body.appendChild(bloc);
  });

  afterEach(() => {
    bloc.remove();
    http.verify();
  });

  async function repondre(liste: ResultatEtudiant[]): Promise<void> {
    http.expectOne(URL).flush(liste);
    fixture.detectChanges();
    await fixture.whenStable();
  }

  async function echouer(): Promise<void> {
    http.expectOne(URL).flush({ detail: 'Erreur fictive.' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    await fixture.whenStable();
  }

  const bouton = () => bloc.querySelector<HTMLButtonElement>('[data-reessayer-resultat]')!;

  it('affiche la note finale, puis le poids et la moyenne du jury par critère', async () => {
    await repondre([RESULTAT]);
    expect(bloc.querySelector('.finale')?.textContent?.trim()).toBe('Note finale : 14,33 / 20');
    expect(bloc.textContent).toContain('Publiée le 29 décembre 2026');
    const lignes = [...bloc.querySelectorAll('tbody tr')].map((l) =>
      [...l.children].map((c) => c.textContent?.trim()),
    );
    expect(lignes).toEqual([
      ['Travail réalisé', '30 %', '14,83'],
      ['Rapport écrit', '40 %', '16,25'],
      ['Présentation orale', '30 %', '12,00'],
    ]);
    // Ni total ni points pondérés : ils sembleraient contredire la note finale.
    expect(bloc.querySelector('tfoot')).toBeNull();
    expect(bloc.textContent?.replace(/\s+/g, ' ')).toContain(
      'les recalculer peut donner un écart de 0,01 point.',
    );
  });

  it('n’affiche rien, ni pendant le chargement, ni avant la publication', async () => {
    expect(bloc.textContent).toBe('');
    await repondre([]);
    expect(bloc.textContent).toBe('');
    expect(bloc.children.length).toBe(0);
  });

  it('n’affiche pas le résultat d’une autre soutenance', async () => {
    await repondre([{ ...RESULTAT, soutenanceId: 12 }]);
    expect(bloc.textContent).toBe('');
  });

  it('montre l’erreur dans son bloc, puis le résultat après « Réessayer », avec le focus', async () => {
    await echouer();
    expect(bloc.querySelector('[role="alert"]')?.textContent).toContain('Erreur fictive.');
    expect(bloc.querySelector('h3')?.textContent).toBe('Mon résultat');

    bouton().click();
    fixture.detectChanges();
    // Pendant l'essai, le bouton reste là, sans lancer un second appel.
    expect(bouton().getAttribute('aria-disabled')).toBe('true');
    await repondre([RESULTAT]);
    expect(bloc.querySelector('[role="alert"]')).toBeNull();
    expect(document.activeElement).toBe(bloc.querySelector('h3'));
  });

  it('garde l’erreur après un second échec, puis disparaît sans rien dire s’il n’y a pas de résultat', async () => {
    await echouer();
    bouton().click();
    await echouer();
    expect(bouton().getAttribute('aria-disabled')).not.toBe('true');

    bouton().click();
    await repondre([]);
    expect(bloc.textContent).toBe('');
    expect(document.activeElement).toBe(bloc);
  });
});
