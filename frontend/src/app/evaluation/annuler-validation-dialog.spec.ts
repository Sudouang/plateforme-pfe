import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { AnnulerValidationDialog } from './annuler-validation-dialog';

describe('AnnulerValidationDialog', () => {
  it('exige un motif d’au moins 10 caractères, puis le renvoie nettoyé', async () => {
    const fermer = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: 'Annuaire LDAP' },
        { provide: MatDialogRef, useValue: { close: fermer } },
      ],
    });
    const fixture = TestBed.createComponent(AnnulerValidationDialog);
    const el = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    const soumettre = async () => {
      el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
      fixture.detectChanges();
      await fixture.whenStable();
    };
    const saisir = (texte: string) => {
      const champ = el.querySelector('textarea')!;
      champ.value = texte;
      champ.dispatchEvent(new Event('input'));
    };

    expect(el.textContent).toContain('Annuaire LDAP');
    saisir('  Trop    ');
    await soumettre();
    expect(fermer).not.toHaveBeenCalled();
    expect(el.querySelector('mat-error')?.textContent).toContain('au moins 10 caractères');

    saisir('  Deux notes inversées ');
    await soumettre();
    expect(fermer).toHaveBeenCalledWith('Deux notes inversées');
  });
});
