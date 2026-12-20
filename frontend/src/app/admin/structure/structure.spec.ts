import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { of } from 'rxjs';
import { Structure } from './structure';
import { Departement, Filiere } from './structure.api';

const gi: Departement = {
  id: 1,
  code: 'GI',
  nom: 'Génie informatique',
  actif: true,
  nombreFilieres: 2,
};
const gc: Departement = { id: 2, code: 'GC', nom: 'Génie civil', actif: true, nombreFilieres: 0 };
const gl: Filiere = {
  id: 10,
  code: 'GL',
  nom: 'Génie logiciel',
  niveau: 'LICENCE',
  departementId: 1,
  departementNom: 'Génie informatique',
  responsable: { id: 5, nom: 'Brahim', prenom: 'Ousmane', email: 'o@insta.td' },
  actif: true,
};
const rt: Filiere = {
  ...gl,
  id: 11,
  code: 'RT',
  nom: 'Réseaux et télécoms',
  responsable: null,
  actif: false,
};

describe('Structure (départements et filières)', () => {
  let http: HttpTestingController;

  function creer() {
    TestBed.configureTestingModule({
      imports: [Structure],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Structure);
    fixture.detectChanges();
    return fixture;
  }

  function repondre(departements: Departement[], filieres: Filiere[]) {
    http.expectOne('/api/admin/departements').flush(departements);
    http.expectOne('/api/admin/filieres').flush(filieres);
  }

  afterEach(() => http.verify());

  it('affiche les départements, les filières et les compteurs', async () => {
    const fixture = creer();
    repondre([gi, gc], [gl, rt]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    expect(el.querySelectorAll('app-carte-indicateur .valeur')[2].textContent).toBe('1'); // filières actives
    expect(el.textContent).toContain('Génie civil');
    expect(el.textContent).toContain('Ousmane Brahim');
    expect(el.textContent).toContain('À désigner');
    expect(el.textContent).toContain('Désactivée');
  });

  it('propose de créer un premier département quand il n’y en a aucun', async () => {
    const fixture = creer();
    repondre([], []);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'Aucun département. Commencez par en créer un.',
    );
  });

  it('réactive une filière puis recharge les listes', async () => {
    const fixture = creer();
    repondre([gi], [rt]);
    await fixture.whenStable();
    fixture.detectChanges();

    const bouton = fixture.nativeElement.querySelector(
      'button[aria-label="Réactiver Réseaux et télécoms"]',
    ) as HTMLButtonElement;
    bouton.click();
    const req = http.expectOne('/api/admin/filieres/11/activation');
    expect(req.request.body).toEqual({ actif: true });
    req.flush({ ...rt, actif: true });
    repondre([gi], [{ ...rt, actif: true }]);
  });

  it('recharge après la création d’un département dans la fenêtre', async () => {
    const fixture = creer();
    repondre([], []);
    await fixture.whenStable();
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(gi) } as never);

    fixture.nativeElement.querySelector('.actions button:last-child').click();
    repondre([gi], []);
    expect(dialogue.open).toHaveBeenCalled();
  });
});
