import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CarteIndicateur } from './carte-indicateur';

@Component({ imports: [CarteIndicateur], template: '' })
class Hote {}

function rendre(gabarit: string): HTMLElement {
  TestBed.overrideTemplate(Hote, gabarit);
  const fixture = TestBed.createComponent(Hote);
  fixture.detectChanges();
  return fixture.nativeElement.querySelector('app-carte-indicateur');
}

describe('CarteIndicateur', () => {
  it('affiche le libellé, la valeur, le détail et une icône décorative', () => {
    const e = rendre(`<app-carte-indicateur libelle="Étudiants pourvus" valeur="12 / 15"
      detail="étudiants de la filière ayant un sujet" icone="group" />`);
    expect(e.querySelector('.libelle')?.textContent).toBe('Étudiants pourvus');
    expect(e.querySelector('.valeur')?.textContent).toBe('12 / 15');
    expect(e.querySelector('.detail')?.textContent).toBe('étudiants de la filière ayant un sujet');
    expect(e.querySelector('mat-icon')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('accepte une valeur numérique, sans détail ni icône', () => {
    const e = rendre('<app-carte-indicateur libelle="Filières" [valeur]="0" />');
    expect(e.querySelector('.valeur')?.textContent).toBe('0');
    expect(e.querySelector('.detail')).toBeNull();
    expect(e.querySelector('mat-icon')).toBeNull();
  });

  it('place le contenu projeté entre la valeur et le détail', () => {
    const e = rendre(`<app-carte-indicateur libelle="Taux" valeur="80 %" detail="8 sur 10">
      <div role="progressbar" aria-valuenow="80"></div></app-carte-indicateur>`);
    expect(e.querySelector('.valeur + [role="progressbar"] + .detail')).not.toBeNull();
  });
});
