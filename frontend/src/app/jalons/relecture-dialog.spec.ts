import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { LivrableVue } from './jalons.api';
import { DonneesRelecture, RelectureDialog } from './relecture-dialog';

const livrable: LivrableVue = {
  id: 31,
  jalonId: 1,
  version: 2,
  nomFichier: 'cdc-v2.pdf',
  format: 'PDF',
  taille: 1_468_006,
  deposePar: 'Fatimé Ahmat',
  deposeLe: '2026-12-10T09:30:00Z',
  enRetard: false,
  statut: 'EN_ATTENTE',
  commentaire: null,
  reluPar: null,
  reluLe: null,
};

describe('RelectureDialog', () => {
  let http: HttpTestingController;
  let fermer: ReturnType<typeof vi.fn>;

  function creer(l: LivrableVue = livrable) {
    fermer = vi.fn();
    const donnees: DonneesRelecture = {
      livrable: l,
      jalon: 'Cahier des charges',
      projet: "Supervision d'un réseau",
    };
    TestBed.configureTestingModule({
      imports: [RelectureDialog],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: donnees },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RelectureDialog);
    fixture.detectChanges();
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }
  afterEach(() => http.verify());

  function ecrire(el: HTMLElement, texte: string) {
    const zone = el.querySelector('textarea') as HTMLTextAreaElement;
    zone.value = texte;
    zone.dispatchEvent(new Event('input'));
  }

  function enregistrer(el: HTMLElement) {
    (el.querySelector('button[type=submit]') as HTMLButtonElement).click();
  }

  it('valide par défaut, sans commentaire obligatoire', () => {
    const { el } = creer();
    expect(el.textContent).toContain('Relire « Cahier des charges »');
    expect(el.textContent).toContain("Supervision d'un réseau – version 2, cdc-v2.pdf");
    expect(el.textContent).toContain('Facultatif.');
    enregistrer(el);
    const requete = http.expectOne('/api/livrables/31/relecture');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ statut: 'VALIDE', commentaire: null });
    const relue = { ...livrable, statut: 'VALIDE', reluPar: 'Hawa Ahmat', reluLe: 'x' };
    requete.flush(relue);
    expect(fermer).toHaveBeenCalledWith(relue);
  });

  it('exige un commentaire pour « à revoir »', () => {
    const { fixture, el } = creer();
    (el.querySelectorAll('input[type=radio]')[1] as HTMLInputElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Obligatoire pour « à revoir ».');

    ecrire(el, '    ');
    enregistrer(el);
    fixture.detectChanges();
    http.expectNone('/api/livrables/31/relecture');
    expect(el.textContent).toContain("Expliquez ce qu'il faut revoir.");

    ecrire(el, '  Complétez le diagramme de classes. ');
    enregistrer(el);
    http
      .expectOne(
        (r) =>
          r.url === '/api/livrables/31/relecture' &&
          r.body.statut === 'A_REVOIR' &&
          r.body.commentaire === 'Complétez le diagramme de classes.',
      )
      .flush({ ...livrable, statut: 'A_REVOIR' });
    expect(fermer).toHaveBeenCalled();
  });

  it('présente la décision par une icône et un texte (US-68)', () => {
    const { el } = creer();
    const options = [...el.querySelectorAll('mat-radio-button .option')];
    expect(options.map((o) => o.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'check_circle Validé',
      'warning À revoir',
    ]);
    expect(options[0].querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('donne le focus au commentaire manquant, puis au refus du serveur (US-68)', async () => {
    const { fixture, el } = creer();
    document.body.append(el);
    (el.querySelectorAll('input[type=radio]')[1] as HTMLInputElement).click();
    fixture.detectChanges();
    enregistrer(el);
    fixture.detectChanges();
    expect(document.activeElement).toBe(el.querySelector('textarea'));

    ecrire(el, 'Complétez le diagramme de classes.');
    enregistrer(el);
    http
      .expectOne('/api/livrables/31/relecture')
      .flush({ detail: 'Version déjà relue.' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    expect(document.activeElement?.getAttribute('role')).toBe('alert');
    el.remove();
  });

  it('reprend le statut et le commentaire déjà posés', () => {
    const { el } = creer({
      ...livrable,
      statut: 'A_REVOIR',
      commentaire: 'Ajoutez la bibliographie.',
      reluPar: 'Hawa Ahmat',
      reluLe: '2026-12-12T08:00:00Z',
    });
    expect((el.querySelectorAll('input[type=radio]')[1] as HTMLInputElement).checked).toBe(true);
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(
      'Ajoutez la bibliographie.',
    );
  });

  it('affiche le refus du serveur sans fermer', () => {
    const { fixture, el } = creer();
    enregistrer(el);
    http
      .expectOne('/api/livrables/31/relecture')
      .flush(
        { detail: 'Une version plus récente a été déposée : relisez-la à la place de celle-ci.' },
        { status: 409, statusText: 'Conflict' },
      );
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain(
      'Une version plus récente a été déposée',
    );
    expect(fermer).not.toHaveBeenCalled();
    expect((el.querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBe(false);
  });
});
