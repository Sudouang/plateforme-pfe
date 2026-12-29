import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService, Session } from '../core/auth/auth.service';
import { Notification } from './notifications.api';
import { FETCH } from '../commun/fetch';
import {
  DELAI_RECONNEXION_MS,
  lireEvenements,
  NotificationsService,
} from './notifications.service';

const session: Session = {
  jeton: 'jeton-ali',
  expiration: new Date(Date.now() + 3_600_000).toISOString(),
  utilisateur: { id: 7, nom: 'Haggar', prenom: 'Ali', email: 'ali@insta.td', role: 'ETUDIANT' },
};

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

/** Un flux SSE simulé : ce que le serveur écrit arrive au service. */
class FluxSimule {
  private controleur!: ReadableStreamDefaultController<Uint8Array>;
  readonly reponse = new Response(
    new ReadableStream<Uint8Array>({ start: (c) => (this.controleur = c) }),
    { status: 200, headers: { 'Content-Type': 'text/event-stream' } },
  );

  ecrire(texte: string): void {
    this.controleur.enqueue(new TextEncoder().encode(texte));
  }

  fermer(): void {
    this.controleur.close();
  }
}

async function attendre(): Promise<void> {
  for (let i = 0; i < 5; i++) {
    await new Promise((r) => setTimeout(r, 0));
  }
}

describe('lireEvenements', () => {
  it('découpe les événements complets et garde le reste', () => {
    const lu = lireEvenements(
      'event:compteur\ndata:{"nonLues":2}\n\n:ping\n\nevent:notification\r\ndata:{"a"',
    );
    expect(lu.evenements).toEqual([{ nom: 'compteur', donnees: '{"nonLues":2}' }]);
    expect(lu.reste).toBe('event:notification\ndata:{"a"');
  });

  it('joint les lignes de données et nomme « message » un événement sans nom', () => {
    expect(lireEvenements('data: a\ndata:b\n\n').evenements).toEqual([
      { nom: 'message', donnees: 'a\nb' },
    ]);
  });
});

describe('NotificationsService', () => {
  let appels: { url: string; init: RequestInit }[];
  let reponses: (() => Promise<Response>)[];

  function creer(connecte = true) {
    if (connecte) {
      sessionStorage.setItem('pfe.session', JSON.stringify(session));
    }
    appels = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: FETCH,
          useValue: (url: string, init: RequestInit) => {
            appels.push({ url, init });
            const suivante = reponses.shift();
            return suivante ? suivante() : new Promise<Response>(() => undefined);
          },
        },
      ],
    });
    const service = TestBed.inject(NotificationsService);
    TestBed.tick();
    return service;
  }

  beforeEach(() => (reponses = []));
  afterEach(() => {
    sessionStorage.clear();
    vi.useRealTimers();
  });

  it("n'ouvre pas de flux sans session", () => {
    creer(false);
    expect(appels).toHaveLength(0);
  });

  it('ouvre le flux avec le jeton et suit le compteur et les nouvelles', async () => {
    const flux = new FluxSimule();
    reponses.push(() => Promise.resolve(flux.reponse));
    const service = creer();
    expect(appels[0].url).toBe('/api/notifications/flux');
    expect(appels[0].init.headers).toEqual({
      Authorization: 'Bearer jeton-ali',
      Accept: 'text/event-stream',
    });

    flux.ecrire('event:compteur\ndata:{"nonLues":3}\n\n');
    await attendre();
    expect(service.nonLues()).toBe(3);

    const n = notification(9, { titre: 'Sujet validé' });
    flux.ecrire(
      `:ping\n\nevent:notification\ndata:${JSON.stringify({ nonLues: 4, notification: n })}`,
    );
    await attendre();
    expect(service.recue()).toBeNull();
    flux.ecrire('\n\n');
    await attendre();
    expect(service.nonLues()).toBe(4);
    expect(service.recue()).toEqual(n);
  });

  it('rouvre un flux coupé après un délai, tant que la session dure', async () => {
    const flux = new FluxSimule();
    reponses.push(() => Promise.resolve(flux.reponse));
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    creer();
    flux.fermer();
    await vi.advanceTimersByTimeAsync(10);
    expect(appels).toHaveLength(1);
    await vi.advanceTimersByTimeAsync(DELAI_RECONNEXION_MS);
    expect(appels).toHaveLength(2);
  });

  it('rouvre aussi après une erreur réseau', async () => {
    reponses.push(() => Promise.reject(new TypeError('réseau')));
    reponses.push(() => Promise.resolve(new Response('indisponible', { status: 503 })));
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    creer();
    await vi.advanceTimersByTimeAsync(DELAI_RECONNEXION_MS + 10);
    expect(appels).toHaveLength(2);
    await vi.advanceTimersByTimeAsync(DELAI_RECONNEXION_MS + 10);
    expect(appels).toHaveLength(3);
  });

  it('ferme le flux à la déconnexion et ne le rouvre pas', async () => {
    const flux = new FluxSimule();
    reponses.push(() => Promise.resolve(flux.reponse));
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const service = creer();
    service.nonLues.set(2);
    TestBed.inject(AuthService).deconnexion();
    TestBed.tick();
    expect((appels[0].init.signal as AbortSignal).aborted).toBe(true);
    expect(service.nonLues()).toBe(0);
    await vi.advanceTimersByTimeAsync(DELAI_RECONNEXION_MS * 2);
    expect(appels).toHaveLength(1);
  });

  it('ferme la session quand le serveur refuse le jeton', async () => {
    reponses.push(() => Promise.resolve(new Response(null, { status: 401 })));
    creer();
    await attendre();
    expect(TestBed.inject(AuthService).estConnecte()).toBe(false);
  });

  it('ouvrir une notification non lue la marque lue puis mène à sa page', () => {
    const service = creer();
    const router = TestBed.inject(Router);
    const navigation = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    service.ouvrirNotification(notification(5, { lien: '/sujets/2' })).subscribe();
    const http = TestBed.inject(HttpTestingController);
    const req = http.expectOne('/api/notifications/5/lue');
    expect(req.request.method).toBe('PUT');
    expect(navigation).not.toHaveBeenCalled();
    req.flush({ nonLues: 1 });
    expect(service.nonLues()).toBe(1);
    expect(navigation).toHaveBeenCalledWith('/sujets/2');

    service.ouvrirNotification(notification(6, { lue: true, lien: '/reunions' })).subscribe();
    http.expectNone('/api/notifications/6/lue');
    expect(navigation).toHaveBeenCalledWith('/reunions');

    service.toutMarquerLu().subscribe();
    http.expectOne('/api/notifications/lues').flush({ nonLues: 0 });
    expect(service.nonLues()).toBe(0);
  });
});
