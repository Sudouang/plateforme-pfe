import { Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { focaliserApresRendu, focaliserPremiereErreur } from './focus';

describe('focaliserPremiereErreur', () => {
  const groupe = new FormGroup({
    a: new FormControl('rempli', Validators.required),
    b: new FormControl('', Validators.required),
    c: new FormControl('', Validators.required),
  });

  function formulaire(): HTMLFormElement {
    const f = document.createElement('form');
    f.innerHTML = `
      <input id="a" formControlName="a" />
      <input id="b" formControlName="b" />
      <input id="c" formControlName="c" />`;
    document.body.append(f);
    return f;
  }

  it('donne le focus au premier champ invalide, dans l’ordre du document', () => {
    const f = formulaire();
    expect(focaliserPremiereErreur(f, groupe)?.id).toBe('b');
    expect(document.activeElement?.id).toBe('b');
    f.remove();
  });

  it('suit l’état des contrôles, même avant le rendu suivant', () => {
    const f = formulaire();
    groupe.controls.b.setValue('corrigé');
    expect(focaliserPremiereErreur(f, groupe)?.id).toBe('c');
    groupe.controls.c.setValue('corrigé');
    expect(focaliserPremiereErreur(f, groupe)).toBeNull();
    f.remove();
  });
});

@Component({
  template: `@if (erreur()) {
    <p #alerte tabindex="-1" role="alert">{{ erreur() }}</p>
  }`,
})
class Hote {
  readonly erreur = signal<string | null>(null);
  private readonly injector = inject(Injector);
  private readonly alerte = viewChild<ElementRef<HTMLElement>>('alerte');

  signaler(message: string): void {
    this.erreur.set(message);
    focaliserApresRendu(this.injector, () => this.alerte()?.nativeElement);
  }
}

describe('focaliserApresRendu', () => {
  it('donne le focus à un message qui vient d’apparaître', async () => {
    const fixture = TestBed.createComponent(Hote);
    document.body.append(fixture.nativeElement);
    fixture.detectChanges();
    fixture.componentInstance.signaler('Le serveur ne répond pas.');
    await fixture.whenStable();
    expect(document.activeElement?.textContent).toBe('Le serveur ne répond pas.');
    fixture.nativeElement.remove();
  });
});
