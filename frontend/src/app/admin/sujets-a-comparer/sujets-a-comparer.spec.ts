import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ReglageSeuil, SujetsAComparer } from './sujets-a-comparer';

const ADRESSE = '/api/admin/seuil-ressemblance';
const reglage = (seuil: number): ReglageSeuil => ({
  seuil,
  conseille: 9,
  minimum: 5,
  maximum: 50,
});

describe('SujetsAComparer (US-57)', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<SujetsAComparer>;
  let el: HTMLElement;
  const annoncer = vi.fn();

  beforeEach(() => {
    annoncer.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: annoncer } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SujetsAComparer);
    fixture.detectChanges();
    el = fixture.nativeElement as HTMLElement;
  });
  afterEach(() => http.verify());

  function recevoir(seuil: number): void {
    http.expectOne(ADRESSE).flush(reglage(seuil));
    fixture.detectChanges();
  }

  function saisir(valeur: string): void {
    const champ = el.querySelector('input')!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  const bouton = (libelle: string) =>
    [...el.querySelectorAll('button')].find((b) => b.textContent!.includes(libelle))!;

  it('explique le réglage et enregistre une nouvelle valeur', () => {
    recevoir(9);
    expect(el.textContent).toContain('Plus bas');
    expect(el.textContent).toContain('Plus haut');
    expect(bouton('Revenir à la valeur conseillée (9 %)').disabled).toBe(true);
    saisir('12');
    const envoi = http.expectOne({ method: 'PUT', url: ADRESSE });
    expect(envoi.request.body).toEqual({ seuil: 12 });
    envoi.flush(reglage(12));
    fixture.detectChanges();
    expect(annoncer).toHaveBeenCalledWith('Seuil réglé à 12 %.', 'OK', { duration: 5000 });
    expect(bouton('Revenir').disabled).toBe(false);
  });

  it('revient à la valeur conseillée en un clic', () => {
    recevoir(20);
    bouton('Revenir').click();
    const envoi = http.expectOne({ method: 'PUT', url: ADRESSE });
    expect(envoi.request.body).toEqual({ seuil: 9 });
    envoi.flush(reglage(9));
    fixture.detectChanges();
    expect(el.querySelector('input')!.value).toBe('9');
  });

  it.each(['', '4', '51', '9.5'])("refuse « %s » avant l'envoi", (valeur) => {
    recevoir(9);
    saisir(valeur);
    expect(el.querySelector('mat-error')!.textContent).toContain('nombre entier de 5 à 50');
  });

  it('affiche les erreurs du serveur et permet de relire le réglage', () => {
    http.expectOne(ADRESSE).flush({ detail: 'Panne fictive.' }, { status: 500, statusText: 'x' });
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')!.textContent).toContain('Panne fictive.');
    bouton('Réessayer').click();
    recevoir(9);
    expect(el.querySelector('[role=alert]')).toBeNull();
    saisir('12');
    http
      .expectOne({ method: 'PUT', url: ADRESSE })
      .flush({ detail: "Aucune année n'est active." }, { status: 409, statusText: 'x' });
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')!.textContent).toContain("Aucune année n'est active.");
    expect(bouton('Réessayer')).toBeUndefined();
  });
});
