import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Component } from '@angular/core';
import { BarreLaterale } from './barre-laterale';
import { nomLu, texteAffiche } from '../commun/nom-lu';

@Component({ template: '' })
class Vide {}

describe('BarreLaterale', () => {
  let fixture: ComponentFixture<BarreLaterale>;
  let element: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [BarreLaterale],
      providers: [
        provideRouter([
          { path: '', component: Vide },
          { path: 'catalogue', component: Vide },
        ]),
      ],
    });
    fixture = TestBed.createComponent(BarreLaterale);
    fixture.componentRef.setInput('role', 'ETUDIANT');
    element = fixture.nativeElement;
    await TestBed.inject(Router).navigateByUrl('/catalogue');
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('affiche les rubriques et les libellés du rôle', () => {
    const titres = [...element.querySelectorAll('.titre-rubrique')].map((t) => t.textContent);
    expect(titres).toEqual(['Espace PFE', 'Soutenances', 'Compte']);
    expect(element.querySelectorAll('a.entree')).toHaveLength(9);
    expect(element.textContent).toContain('Mon binôme');
  });

  it("met en évidence l'entrée de la page affichée", () => {
    const actifs = element.querySelectorAll('a.entree.actif');
    expect(actifs).toHaveLength(1);
    expect(actifs[0].textContent).toContain('Catalogue des sujets');
    expect(actifs[0].getAttribute('aria-current')).toBe('page');
  });

  it('repliée, ne garde que les icônes avec le libellé comme nom accessible', () => {
    fixture.componentRef.setInput('reduite', true);
    fixture.detectChanges();
    expect(element.classList).toContain('reduite');
    expect(element.querySelector('.titre-rubrique')).toBeNull();
    const premiere = element.querySelector('a.entree');
    expect(premiere?.getAttribute('aria-label')).toBe('Tableau de bord');
    expect(premiere?.getAttribute('title')).toBe('Tableau de bord');
    expect(premiere?.querySelector('span')).toBeNull();
    expect(element.querySelector('.reduire')?.getAttribute('aria-expanded')).toBe('false');
  });

  it('lit le lien de la marque à partir de son texte affiché (US-70, WCAG 2.5.3)', () => {
    const marque = element.querySelector('a.marque')!;
    expect(marque.hasAttribute('aria-label')).toBe(false);
    expect(texteAffiche(marque)).toBe('PFE INSTA Abéché Gestion des PFE');
    expect(nomLu(marque)).toBe('PFE INSTA Abéché Gestion des PFE tableau de bord');
    expect(nomLu(marque).startsWith(texteAffiche(marque))).toBe(true);
  });

  it('repliée, lit encore la marque à partir du logo affiché (US-70)', () => {
    fixture.componentRef.setInput('reduite', true);
    fixture.detectChanges();
    const marque = element.querySelector('a.marque')!;
    expect(texteAffiche(marque)).toBe('PFE');
    expect(nomLu(marque)).toBe('PFE INSTA Abéché Gestion des PFE tableau de bord');
  });

  it('demande à se replier, et signale chaque navigation', () => {
    let bascules = 0;
    let navigations = 0;
    fixture.componentInstance.basculer.subscribe(() => bascules++);
    fixture.componentInstance.navigue.subscribe(() => navigations++);
    (element.querySelector('.reduire') as HTMLButtonElement).click();
    (element.querySelector('a.entree') as HTMLAnchorElement).click();
    expect(bascules).toBe(1);
    expect(navigations).toBe(1);
  });

  it("n'offre pas le bouton de repli sur mobile", () => {
    fixture.componentRef.setInput('mobile', true);
    fixture.detectChanges();
    expect(element.querySelector('.reduire')).toBeNull();
  });
});
