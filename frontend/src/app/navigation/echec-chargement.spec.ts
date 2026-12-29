import { DOCUMENT } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FETCH } from '../commun/fetch';
import { EchecChargement } from './echec-chargement';

describe('EchecChargement', () => {
  const recharger = vi.fn();
  const appel = vi.fn();
  let fixture: ComponentFixture<EchecChargement>;

  beforeEach(() => {
    recharger.mockReset();
    appel.mockReset();
    TestBed.configureTestingModule({ providers: [{ provide: FETCH, useValue: appel }] });
    // Le composant n'emploie que ces deux propriétés ; un vrai rechargement est impossible ici.
    const faux = { baseURI: '/', defaultView: { location: { reload: recharger } } };
    TestBed.overrideComponent(EchecChargement, {
      set: { providers: [{ provide: DOCUMENT, useValue: faux }] },
    });
    fixture = TestBed.createComponent(EchecChargement);
    fixture.detectChanges();
  });

  const element = () => fixture.nativeElement as HTMLElement;
  const bouton = () => element().querySelector('button')!;
  async function cliquer(): Promise<void> {
    bouton().click();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('recharge la page quand le serveur répond, une seule fois malgré un double clic', async () => {
    appel.mockResolvedValue(new Response('', { status: 200 }));
    bouton().click();
    fixture.detectChanges();
    expect(bouton().textContent?.trim()).toBe('Vérification…');
    await cliquer();
    expect(appel).toHaveBeenCalledTimes(1);
    expect(appel).toHaveBeenCalledWith('/', { cache: 'no-store' });
    expect(recharger).toHaveBeenCalledTimes(1);
  });

  it('garde le message et permet un nouvel essai sans réseau ou si le serveur est en panne', async () => {
    appel.mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await cliquer();
    expect(element().querySelector('[role="alert"]')!.textContent).toContain('ne répond toujours');
    expect(bouton().textContent?.trim()).toBe('Réessayer');

    appel.mockResolvedValueOnce(new Response('', { status: 502 }));
    await cliquer();
    expect(recharger).not.toHaveBeenCalled();

    appel.mockResolvedValueOnce(new Response('', { status: 200 }));
    await cliquer();
    expect(recharger).toHaveBeenCalledTimes(1);
  });
});
