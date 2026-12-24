import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AVIS_IMPORTANTS, Profil } from './profil';
import { Profil as Vue } from './profil.api';

const hawa: Vue = {
  id: 127,
  nom: 'Ahmat',
  prenom: 'Hawa',
  email: 'hawa.ahmat@insta.example',
  role: 'ENSEIGNANT',
  courrielsSecondaires: true,
  specialites: null,
};

describe('Profil', () => {
  let fixture: ComponentFixture<Profil>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Profil],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(Profil);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
  });

  function charger(v: Vue = hawa) {
    http.expectOne('/api/profil').flush(v);
    fixture.detectChanges();
  }

  function caseACocher(): HTMLInputElement {
    return fixture.nativeElement.querySelector('mat-checkbox input');
  }

  function texte(): string {
    return fixture.nativeElement.textContent;
  }

  it('montre le compte et les avis toujours envoyés', () => {
    charger();
    expect(texte()).toContain('Hawa Ahmat');
    expect(texte()).toContain('hawa.ahmat@insta.example');
    expect(texte()).toContain('Enseignant');
    expect(fixture.nativeElement.querySelectorAll('.importants li')).toHaveLength(
      AVIS_IMPORTANTS.length,
    );
    expect(texte()).toContain('Rappel trois jours avant la date limite');
    expect(caseACocher().checked).toBe(true);
  });

  it('enregistre le choix dès que la case change', () => {
    charger();
    caseACocher().click();
    fixture.detectChanges();
    const req = http.expectOne('/api/profil/preferences');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ courrielsSecondaires: false });
    expect(caseACocher().disabled).toBe(true);
    req.flush({ ...hawa, courrielsSecondaires: false });
    fixture.detectChanges();
    expect(caseACocher().checked).toBe(false);
    expect(fixture.nativeElement.querySelector('[role="status"]')?.textContent).toContain(
      'Préférence enregistrée.',
    );
  });

  it('remet la case en place si l’enregistrement échoue', () => {
    charger({ ...hawa, courrielsSecondaires: false });
    caseACocher().click();
    fixture.detectChanges();
    http
      .expectOne('/api/profil/preferences')
      .flush({ detail: 'Erreur.' }, { status: 500, statusText: 'Erreur' });
    fixture.detectChanges();
    expect(caseACocher().checked).toBe(false);
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Erreur.');
    expect(fixture.nativeElement.querySelector('[role="status"]')).toBeNull();
  });

  it('propose de réessayer si le profil ne se charge pas', () => {
    http.expectOne('/api/profil').flush(null, { status: 0, statusText: 'Hors ligne' });
    fixture.detectChanges();
    expect(texte()).toContain('Le serveur ne répond pas.');
    (fixture.nativeElement.querySelector('[role="alert"] button') as HTMLButtonElement).click();
    charger();
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeNull();
  });

  it('montre « Mes spécialités » à un enseignant et la met à jour après enregistrement', () => {
    charger({ ...hawa, specialites: ['Réseaux'] });
    http.expectOne('/api/profil/specialites/suggestions').flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-mes-specialites')).not.toBeNull();
    expect(texte()).toContain('Réseaux');
  });

  it('ne montre pas « Mes spécialités » à un rôle qui n’en a pas', () => {
    charger({ ...hawa, role: 'ETUDIANT', specialites: null });
    http.expectNone('/api/profil/specialites/suggestions');
    expect(fixture.nativeElement.querySelector('app-mes-specialites')).toBeNull();
  });
});
