import { OverlayContainer } from '@angular/cdk/overlay';
import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { Confirmation, DemandeConfirmation } from './confirmation';

const demande: DemandeConfirmation = {
  titre: 'Supprimer le compte rendu',
  message: 'Supprimer le compte rendu de la réunion du 17/12/2026 ?',
  action: 'Supprimer',
  danger: true,
};

/** Attend que le dialogue, chargé à la demande, soit dans le DOM. */
async function dialogue(conteneur: HTMLElement): Promise<HTMLElement> {
  for (let i = 0; i < 50; i++) {
    TestBed.inject(ApplicationRef).tick();
    const el = conteneur.querySelector<HTMLElement>('mat-dialog-container');
    if (el?.querySelector('.confirmer')) {
      return el;
    }
    await new Promise((r) => setTimeout(r, 10));
  }
  throw new Error('Dialogue absent');
}

async function fermeture(conteneur: HTMLElement): Promise<void> {
  for (let i = 0; i < 50 && conteneur.querySelector('mat-dialog-container'); i++) {
    TestBed.inject(ApplicationRef).tick();
    await new Promise((r) => setTimeout(r, 10));
  }
}

describe('Confirmation', () => {
  let service: Confirmation;
  let conteneur: HTMLElement;

  beforeEach(() => {
    service = TestBed.inject(Confirmation);
    conteneur = TestBed.inject(OverlayContainer).getContainerElement();
  });
  afterEach(() => TestBed.inject(MatDialog).closeAll());

  it('affiche titre, message et action, en alertdialog, focus sur « Annuler »', async () => {
    service.demander(demande).subscribe();
    const el = await dialogue(conteneur);
    expect(conteneur.querySelector('[role=alertdialog]')).not.toBeNull();
    expect(el.querySelector('h2')?.textContent).toContain('Supprimer le compte rendu');
    expect(el.querySelector('.message')?.textContent).toBe(demande.message);
    const confirmer = el.querySelector<HTMLButtonElement>('button.confirmer')!;
    expect(confirmer.textContent?.trim()).toBe('Supprimer');
    expect(confirmer.classList).toContain('danger');
    for (let i = 0; i < 50 && !document.activeElement?.classList.contains('annuler'); i++) {
      TestBed.inject(ApplicationRef).tick();
      await new Promise((r) => setTimeout(r, 10));
    }
    expect(document.activeElement?.classList).toContain('annuler');
    el.querySelector<HTMLButtonElement>('button.annuler')!.click();
    await fermeture(conteneur);
  });

  it('répond oui avec le bouton d’action, non avec « Annuler »', async () => {
    const reponses: boolean[] = [];
    service.demander(demande).subscribe((r) => reponses.push(r));
    (await dialogue(conteneur)).querySelector<HTMLButtonElement>('button.confirmer')!.click();
    await fermeture(conteneur);
    service.demander({ ...demande, danger: false }).subscribe((r) => reponses.push(r));
    const el = await dialogue(conteneur);
    expect(el.querySelector('button.confirmer')?.classList).not.toContain('danger');
    el.querySelector<HTMLButtonElement>('button.annuler')!.click();
    await fermeture(conteneur);
    expect(reponses).toEqual([true, false]);
  });

  it('n’ouvre qu’un dialogue à la fois : une seconde demande répond non aussitôt', async () => {
    const reponses: boolean[] = [];
    service.demander(demande).subscribe((r) => reponses.push(r));
    service.demander(demande).subscribe((r) => reponses.push(r));
    expect(reponses).toEqual([false]);
    const el = await dialogue(conteneur);
    expect(conteneur.querySelectorAll('mat-dialog-container').length).toBe(1);
    el.querySelector<HTMLButtonElement>('button.confirmer')!.click();
    await fermeture(conteneur);
    expect(reponses).toEqual([false, true]);
  });

  it('accepte une seconde confirmation enchaînée sur la première', async () => {
    const reponses: boolean[] = [];
    service.demander(demande).subscribe((premiere) => {
      reponses.push(premiere);
      service.demander({ ...demande, titre: 'Seconde' }).subscribe((r) => reponses.push(r));
    });
    (await dialogue(conteneur)).querySelector<HTMLButtonElement>('button.confirmer')!.click();
    await fermeture(conteneur);
    const el = await dialogue(conteneur);
    expect(el.querySelector('h2')?.textContent).toContain('Seconde');
    el.querySelector<HTMLButtonElement>('button.confirmer')!.click();
    await fermeture(conteneur);
    expect(reponses).toEqual([true, true]);
  });
});
