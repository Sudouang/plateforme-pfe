import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { PublierResultatsDialog } from './publier-resultats-dialog';
import { ApercuPublication } from './resultats.api';

const ADRESSE = '/api/filieres/1/publication-resultats';

const apercu = (surcharge: Partial<ApercuPublication> = {}): ApercuPublication => ({
  liste: 'v21,s8NON_VALIDEE',
  aPublier: [{ projet: 'Annuaire', etudiants: ['Abdel Mahamat', 'Fatimé Ali'] }],
  nonPublies: [],
  dejaPublies: 0,
  aPrevenir: 2,
  nonPrevenus: [],
  ...surcharge,
});

describe('PublierResultatsDialog', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<PublierResultatsDialog>;
  const fermer = vi.fn();

  beforeEach(() => {
    fermer.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: { filiereId: 1, code: 'RT' } },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(PublierResultatsDialog);
    fixture.detectChanges();
  });
  afterEach(() => http.verify());

  const racine = () => fixture.nativeElement as HTMLElement;
  const net = (e: Element | null) => (e?.textContent ?? '').replace(/\s+/g, ' ').trim();
  const texte = (selecteur: string) => net(racine().querySelector(selecteur));

  function afficher(a: ApercuPublication): void {
    http.expectOne(ADRESSE).flush(a);
    fixture.detectChanges();
  }

  it('compte et nomme ce qui sera publié et le reste, avec la raison', () => {
    const etudiants = ['Hawa Ahmat'];
    afficher(
      apercu({
        nonPublies: [
          { projet: 'A', etudiants, raison: 'NON_VALIDEE', notesSaisies: 4, notesAttendues: 4 },
          { projet: 'B', etudiants, raison: 'NOTE_MANQUANTE', notesSaisies: 3, notesAttendues: 4 },
          { projet: 'C', etudiants, raison: 'NON_PLACEE', notesSaisies: 0, notesAttendues: 0 },
        ],
        dejaPublies: 2,
        aPrevenir: 1,
        nonPrevenus: ['Fatimé Ali'],
      }),
    );
    expect(texte('.attention')).toContain("La publication ne s'annule pas");
    expect(texte('#a-publier')).toBe('1 résultat à publier');
    expect(texte('.a-publier li')).toBe('« Annuaire », Abdel Mahamat et Fatimé Ali');
    expect(texte('.prevenus')).toBe(
      '1 étudiant recevra une notification et un e-mail, sans la note. ' +
        'Compte désactivé, à prévenir autrement : Fatimé Ali.',
    );
    expect(texte('#non-publies')).toBe('3 résultats non publiés');
    expect(Array.from(racine().querySelectorAll('.non-publies li'), net)).toEqual([
      '« A », Hawa Ahmat : notes pas encore validées',
      '« B », Hawa Ahmat : note manquante (3 sur 4)',
      '« C », Hawa Ahmat : soutenance non placée dans le planning',
    ]);
    expect(texte('.deja')).toBe('Déjà publiés : 2 résultats.');

    racine().querySelector<HTMLButtonElement>('.confirmer')!.click();
    expect(fermer).toHaveBeenCalledWith('v21,s8NON_VALIDEE');
  });

  it('dit clairement qu’il n’y a rien à publier, sans bouton pour publier', () => {
    afficher(apercu({ aPublier: [], aPrevenir: 0, dejaPublies: 1 }));
    expect(texte('.rien span')).toBe(
      'Aucun résultat à publier. Tous les résultats de la filière sont déjà publiés.',
    );
    expect(racine().querySelector('.confirmer')).toBeNull();
    expect(texte('.renoncer')).toBe('Fermer');
    // Sans bouton dans la liste, c'est le contenu qui reçoit le focus pour défiler au clavier.
    expect(racine().querySelector('mat-dialog-content')!.getAttribute('tabindex')).toBe('0');
  });

  it('demande de valider d’abord quand rien n’est validé', () => {
    afficher(
      apercu({
        aPublier: [],
        nonPublies: [
          {
            projet: 'A',
            etudiants: ['Hawa Ahmat'],
            raison: 'NON_VALIDEE',
            notesSaisies: 4,
            notesAttendues: 4,
          },
        ],
      }),
    );
    expect(texte('.rien span')).toContain("Validez d'abord les notes d'au moins une soutenance.");
    expect(texte('#non-publies')).toBe('1 résultat non publié');
  });

  it('affiche le refus du serveur', () => {
    http
      .expectOne(ADRESSE)
      .flush(
        { detail: 'Le planning des soutenances de RT n’est pas publié.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(texte('[role="alert"]')).toContain('n’est pas publié');
    expect(racine().querySelector('.confirmer')).toBeNull();
  });
});
