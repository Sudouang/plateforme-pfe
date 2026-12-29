import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Notifications, TAILLE_PAGE } from './notifications';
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

describe('Notifications', () => {
  let fixture: ComponentFixture<Notifications>;
  let http: HttpTestingController;
  let service: NotificationsService;

  function page(n: number) {
    return http.expectOne(
      (r) =>
        r.url === '/api/notifications' &&
        r.params.get('page') === `${n}` &&
        r.params.get('taille') === `${TAILLE_PAGE}`,
    );
  }

  function texte(): string {
    return fixture.nativeElement.textContent;
  }

  function boutonNomme(nom: string): HTMLButtonElement | undefined {
    return [...fixture.nativeElement.querySelectorAll('button')].find((b: HTMLButtonElement) =>
      b.textContent?.includes(nom),
    );
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Notifications],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: FETCH, useValue: () => new Promise<Response>(() => undefined) },
      ],
    });
    fixture = TestBed.createComponent(Notifications);
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(NotificationsService);
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture.detectChanges();
  });

  it('liste les notifications par pages, les non lues en évidence', () => {
    page(0).flush({
      nonLues: 1,
      suivante: true,
      notifications: [
        notification(3, { titre: 'Livrable à revoir : Conception' }),
        notification(2, { lue: true }),
      ],
    });
    fixture.detectChanges();
    expect(texte()).toContain('Livrable à revoir : Conception');
    expect(texte()).toContain('8 janvier 2027 à');
    expect(fixture.nativeElement.querySelectorAll('.avis.non-lue')).toHaveLength(1);
    // US-68 : la non lue porte une étiquette « Nouvelle », lue avant son titre.
    const nouvelle = fixture.nativeElement.querySelector('.avis.non-lue app-etiquette.nouvelle');
    expect(nouvelle?.textContent).toContain('Nouvelle');
    expect(fixture.nativeElement.querySelectorAll('app-etiquette.nouvelle')).toHaveLength(1);
    expect(service.nonLues()).toBe(1);

    boutonNomme('Afficher plus')?.click();
    page(1).flush({
      nonLues: 1,
      suivante: false,
      notifications: [notification(2, { lue: true }), notification(1, { titre: 'Sujet validé' })],
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.avis')).toHaveLength(3);
    expect(boutonNomme('Afficher plus')).toBeUndefined();
  });

  it('ouvre une notification et marque tout comme lu', () => {
    page(0).flush({
      nonLues: 2,
      suivante: false,
      notifications: [notification(2, { lien: '/reunions' }), notification(1)],
    });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.avis') as HTMLElement).click();
    http.expectOne('/api/notifications/2/lue').flush({ nonLues: 1 });
    expect(TestBed.inject(Router).navigateByUrl).toHaveBeenCalledWith('/reunions');

    fixture.detectChanges();
    boutonNomme('Tout marquer comme lu')?.click();
    http.expectOne('/api/notifications/lues').flush({ nonLues: 0 });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.avis.non-lue')).toHaveLength(0);
    expect(boutonNomme('Tout marquer comme lu')).toBeUndefined();
  });

  it('ajoute en tête une notification reçue par le flux', () => {
    page(0).flush({ nonLues: 0, suivante: false, notifications: [] });
    fixture.detectChanges();
    expect(texte()).toContain('Aucune notification pour le moment.');
    service.recue.set(notification(4, { titre: 'Jalons de l’année 2026-2027' }));
    TestBed.tick();
    fixture.detectChanges();
    expect(texte()).toContain('Jalons de l’année 2026-2027');
  });

  it('affiche l’erreur et permet de réessayer', () => {
    page(0).flush({ detail: 'Erreur.' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Erreur.');
    boutonNomme('Réessayer')?.click();
    page(0).flush({ nonLues: 0, suivante: false, notifications: [] });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeNull();
  });
});
