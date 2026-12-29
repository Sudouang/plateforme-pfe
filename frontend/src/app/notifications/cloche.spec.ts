import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Cloche, libelleCloche, TAILLE_MENU } from './cloche';
import { FETCH } from '../commun/fetch';
import { NotificationsService } from './notifications.service';
import { Notification } from './notifications.api';

registerLocaleData(localeFr);

function notification(id: number, n: Partial<Notification> = {}): Notification {
  return {
    id,
    titre: `Avis ${id}`,
    message: 'Message',
    lien: '/jalons',
    creeLe: '2027-01-08T09:30:00Z',
    lue: false,
    ...n,
  };
}

describe('Cloche', () => {
  let fixture: ComponentFixture<Cloche>;
  let http: HttpTestingController;
  let service: NotificationsService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Cloche],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: FETCH, useValue: () => new Promise<Response>(() => undefined) },
      ],
    });
    fixture = TestBed.createComponent(Cloche);
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(NotificationsService);
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture.detectChanges();
  });

  function bouton(): HTMLButtonElement {
    return fixture.nativeElement.querySelector('button.cloche');
  }

  function ouvrirMenu() {
    bouton().click();
    fixture.detectChanges();
    http
      .expectOne(
        (r) => r.url === '/api/notifications' && r.params.get('taille') === `${TAILLE_MENU}`,
      )
      .flush({
        nonLues: 1,
        suivante: true,
        notifications: [
          notification(2, { titre: 'Sujet validé', lien: '/sujets/2' }),
          notification(1, { titre: 'Réunion du 8 janvier 2027', lue: true }),
        ],
      });
    fixture.detectChanges();
  }

  function panneau(): HTMLElement {
    return document.querySelector('.menu-notifications') as HTMLElement;
  }

  it('nomme le nombre de non lues pour les lecteurs d’écran', () => {
    expect(libelleCloche(0)).toBe('Notifications, aucune non lue');
    expect(libelleCloche(1)).toBe('Notifications, 1 non lue');
    expect(libelleCloche(3)).toBe('Notifications, 3 non lues');
  });

  it('montre le nombre de non lues en pastille, caché à zéro', () => {
    const pastille = () => fixture.nativeElement.querySelector('.mat-badge-content') as HTMLElement;
    expect(fixture.nativeElement.querySelector('.mat-badge-hidden')).not.toBeNull();
    service.nonLues.set(3);
    fixture.detectChanges();
    expect(pastille().textContent).toContain('3');
    expect(bouton().getAttribute('aria-label')).toBe('Notifications, 3 non lues');
    service.nonLues.set(120);
    fixture.detectChanges();
    expect(pastille().textContent).toContain('99+');
  });

  it('charge les dix dernières à l’ouverture, les non lues marquées', () => {
    ouvrirMenu();
    const avis = panneau().querySelectorAll('.avis');
    expect(avis).toHaveLength(2);
    expect(avis[0].classList).toContain('non-lue');
    expect(avis[0].textContent).toContain('Sujet validé');
    expect(avis[0].textContent).toContain('8 janv. à');
    expect(avis[1].classList).not.toContain('non-lue');
    // US-68 : « Nouvelle » écrit en toutes lettres, pas seulement un fond coloré.
    expect(avis[0].querySelector('app-etiquette.nouvelle')?.textContent).toContain('Nouvelle');
    expect(avis[1].querySelector('app-etiquette.nouvelle')).toBeNull();
    expect(service.nonLues()).toBe(1);
    expect(panneau().querySelector('a.tout')?.getAttribute('href')).toBe('/notifications');
  });

  it('ouvrir une notification la marque lue et mène à sa page', () => {
    ouvrirMenu();
    (panneau().querySelector('.avis') as HTMLElement).click();
    http.expectOne('/api/notifications/2/lue').flush({ nonLues: 0 });
    fixture.detectChanges();
    expect(TestBed.inject(Router).navigateByUrl).toHaveBeenCalledWith('/sujets/2');
    expect(service.nonLues()).toBe(0);
  });

  it('« Tout marquer comme lu » vide le compteur', () => {
    ouvrirMenu();
    const tout = [...panneau().querySelectorAll('button')].find((b) =>
      b.textContent?.includes('Tout marquer comme lu'),
    ) as HTMLButtonElement;
    tout.click();
    http.expectOne('/api/notifications/lues').flush({ nonLues: 0 });
    fixture.detectChanges();
    expect(panneau().querySelectorAll('.non-lue')).toHaveLength(0);
    expect(service.nonLues()).toBe(0);
  });

  it('ajoute en tête une notification reçue pendant que le menu est ouvert', () => {
    ouvrirMenu();
    service.recue.set(notification(3, { titre: 'Livrable à revoir : Conception' }));
    TestBed.tick();
    fixture.detectChanges();
    expect(panneau().querySelector('.avis')?.textContent).toContain(
      'Livrable à revoir : Conception',
    );
  });

  it('affiche l’erreur si la liste ne se charge pas', () => {
    bouton().click();
    fixture.detectChanges();
    http
      .expectOne((r) => r.url === '/api/notifications')
      .flush({ detail: 'Le serveur ne répond pas.' }, { status: 503, statusText: 'Indisponible' });
    fixture.detectChanges();
    expect(panneau().querySelector('[role="alert"]')?.textContent).toContain(
      'Le serveur ne répond pas.',
    );
  });
});
