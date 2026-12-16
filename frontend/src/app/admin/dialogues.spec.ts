import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Compte } from './comptes/comptes.api';
import { CompteDialog } from './comptes/compte-dialog';
import { DepartementDialog } from './structure/departement-dialog';
import { FiliereDialog } from './structure/filiere-dialog';
import { Departement, Filiere } from './structure/structure.api';

const gi: Departement = { id: 1, code: 'GI', nom: 'Génie informatique', actif: true, nombreFilieres: 1 } as Departement;
const ancien: Departement = { id: 2, code: 'OLD', nom: 'Ancien département', actif: false, nombreFilieres: 0 } as Departement;
const gl: Filiere = {
  id: 5,
  code: 'GL',
  nom: 'Génie logiciel',
  niveau: 'LICENCE',
  departementId: 1,
  departementNom: 'Génie informatique',
  responsable: { id: 9, nom: 'Brahim', prenom: 'Ousmane' },
  actif: true,
} as Filiere;

/** Accès au formulaire protégé d'un dialogue, pour remplir les listes déroulantes. */
function formulaire(composant: unknown): FormGroup {
  return (composant as { formulaire: FormGroup }).formulaire;
}

function soumettre(el: HTMLElement) {
  el.querySelector('form')!.dispatchEvent(new Event('submit'));
}

function configurer(composant: unknown, donnees: unknown) {
  const fermer = vi.fn();
  TestBed.configureTestingModule({
    imports: [composant as never],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: MatDialogRef, useValue: { close: fermer } },
      { provide: MAT_DIALOG_DATA, useValue: donnees },
    ],
  });
  return { http: TestBed.inject(HttpTestingController), fermer };
}

describe('DepartementDialog', () => {
  it('crée un département puis ferme avec le résultat', async () => {
    const { http, fermer } = configurer(DepartementDialog, null);
    const fixture = TestBed.createComponent(DepartementDialog);
    fixture.detectChanges();
    formulaire(fixture.componentInstance).setValue({ code: 'GC', nom: 'Génie civil' });
    soumettre(fixture.nativeElement);
    const req = http.expectOne({ method: 'POST', url: '/api/admin/departements' });
    expect(req.request.body).toEqual({ code: 'GC', nom: 'Génie civil' });
    req.flush({ id: 3, code: 'GC', nom: 'Génie civil', actif: true });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalledWith(expect.objectContaining({ code: 'GC' }));
    http.verify();
  });

  it('modifie un département existant', () => {
    const { http } = configurer(DepartementDialog, gi);
    const fixture = TestBed.createComponent(DepartementDialog);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Modifier le département');
    soumettre(fixture.nativeElement);
    http.expectOne({ method: 'PUT', url: '/api/admin/departements/1' }).flush(gi);
    http.verify();
  });

  it("refuse un code mal formé et affiche le refus du serveur", async () => {
    const { http } = configurer(DepartementDialog, null);
    const fixture = TestBed.createComponent(DepartementDialog);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    formulaire(fixture.componentInstance).setValue({ code: 'G I!', nom: 'X' });
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/admin/departements');
    expect(el.textContent).toContain('Lettres, chiffres ou tirets');

    formulaire(fixture.componentInstance).setValue({ code: 'GI', nom: 'Doublon' });
    soumettre(el);
    http.expectOne('/api/admin/departements').flush(
      { detail: 'Un département porte déjà le code GI.' },
      { status: 409, statusText: 'Conflict' },
    );
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('déjà le code GI');
    http.verify();
  });
});

describe('FiliereDialog', () => {
  function creer(filiere: Filiere | null) {
    const outils = configurer(FiliereDialog, { filiere, departements: [gi, ancien] });
    const fixture = TestBed.createComponent(FiliereDialog);
    fixture.detectChanges();
    outils.http
      .expectOne('/api/admin/responsables-possibles')
      .flush([{ id: 9, nom: 'Brahim', prenom: 'Ousmane' }]);
    fixture.detectChanges();
    return { ...outils, fixture, el: fixture.nativeElement as HTMLElement };
  }

  it("n'enregistre pas sans département", () => {
    const { http, fixture, el } = creer(null);
    formulaire(fixture.componentInstance).patchValue({ code: 'RT', nom: 'Réseaux' });
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/admin/filieres');
    expect(el.textContent).toContain('Choisissez un département.');
    http.verify();
  });

  it('crée une filière sans responsable', async () => {
    const { http, fermer, fixture, el } = creer(null);
    // Seuls les départements actifs sont proposés.
    expect((fixture.componentInstance as unknown as { departementsChoisissables: Departement[] })
      .departementsChoisissables).toEqual([gi]);
    formulaire(fixture.componentInstance).patchValue({ code: 'RT', nom: 'Réseaux', niveau: 'MASTER', departementId: 1 });
    soumettre(el);
    const req = http.expectOne({ method: 'POST', url: '/api/admin/filieres' });
    expect(req.request.body).toEqual({
      code: 'RT',
      nom: 'Réseaux',
      niveau: 'MASTER',
      departementId: 1,
      responsableId: null,
    });
    req.flush({ ...gl, id: 6, code: 'RT' });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
    http.verify();
  });

  it('modifie une filière en gardant son responsable, et affiche les erreurs', async () => {
    const { http, fixture, el } = creer(gl);
    expect(el.textContent).toContain('Modifier la filière');
    soumettre(el);
    const req = http.expectOne({ method: 'PUT', url: '/api/admin/filieres/5' });
    expect(req.request.body.responsableId).toBe(9);
    req.flush({ detail: 'Le responsable doit être un enseignant actif.' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('enseignant actif');
    http.verify();
  });
});

describe('CompteDialog', () => {
  const enseignant: Compte = {
    id: 7,
    nom: 'Brahim',
    prenom: 'Ousmane',
    email: 'o.brahim@insta.example',
    role: 'ENSEIGNANT',
    actif: true,
    dateCreation: '2026-12-14T10:00:00Z',
    matricule: null,
    filiereId: null,
    filiereNom: null,
    grade: 'Maître-assistant',
    departementId: 1,
    departementNom: 'Génie informatique',
    capaciteEncadrement: 5,
    entreprise: null,
    fonction: null,
  };

  function creer(compte: Compte | null) {
    const outils = configurer(CompteDialog, compte);
    const fixture = TestBed.createComponent(CompteDialog);
    fixture.detectChanges();
    outils.http.expectOne('/api/admin/filieres').flush([gl]);
    outils.http.expectOne('/api/admin/departements').flush([gi, ancien]);
    fixture.detectChanges();
    return { ...outils, fixture, el: fixture.nativeElement as HTMLElement, f: formulaire(fixture.componentInstance) };
  }

  it("exige le matricule et la filière d'un étudiant", () => {
    const { http, fixture, el, f } = creer(null);
    expect(el.textContent).toContain('recevra un e-mail');
    f.patchValue({ prenom: 'Zara', nom: 'Djibrine', email: 'zara@insta.example' });
    soumettre(el);
    fixture.detectChanges();
    http.expectNone('/api/admin/utilisateurs');
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Complétez les informations propres au rôle');
    http.verify();
  });

  it("crée un étudiant sans champs d'enseignant", async () => {
    const { http, fermer, fixture, el, f } = creer(null);
    f.patchValue({ prenom: 'Zara', nom: 'Djibrine', email: 'zara@insta.example', matricule: 'GL-1', filiereId: 5 });
    soumettre(el);
    const req = http.expectOne({ method: 'POST', url: '/api/admin/utilisateurs' });
    expect(req.request.body).toEqual({
      nom: 'Djibrine',
      prenom: 'Zara',
      email: 'zara@insta.example',
      role: 'ETUDIANT',
      matricule: 'GL-1',
      filiereId: 5,
      grade: null,
      departementId: null,
      capaciteEncadrement: null,
      entreprise: null,
      fonction: null,
    });
    req.flush({ ...enseignant, id: 8, role: 'ETUDIANT' });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
    http.verify();
  });

  it('affiche les champs du rôle choisi et modifie un enseignant', async () => {
    const { http, fixture, el, f } = creer(enseignant);
    expect(el.textContent).toContain('Département');
    expect(el.textContent).not.toContain('Matricule');
    expect(el.textContent).not.toContain('recevra un e-mail');

    (f.get('capaciteEncadrement') as FormControl).setValue(8);
    soumettre(el);
    const req = http.expectOne({ method: 'PUT', url: '/api/admin/utilisateurs/7' });
    expect(req.request.body).toEqual(expect.objectContaining({
      role: 'ENSEIGNANT', departementId: 1, capaciteEncadrement: 8, matricule: null, filiereId: null,
    }));
    req.flush({ detail: "Un compte utilise déjà l'adresse o.brahim@insta.example." }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('utilise déjà');

    f.patchValue({ role: 'ETUDIANT' });
    fixture.detectChanges();
    expect(el.textContent).toContain('Matricule');
    http.verify();
  });

  it("exige l'entreprise d'un encadrant externe et l'envoie avec sa fonction", async () => {
    const { http, fermer, fixture, el, f } = creer(null);
    f.patchValue({
      prenom: 'Khalil',
      nom: 'Adoum',
      email: 'k.adoum@exemple-telecom.example',
      role: 'ENCADRANT_EXTERNE',
    });
    fixture.detectChanges();
    expect(el.textContent).toContain('Entreprise');
    expect(el.textContent).not.toContain('Département');
    soumettre(el);
    fixture.detectChanges();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('Complétez les informations');
    http.expectNone('/api/admin/utilisateurs');

    f.patchValue({ entreprise: 'Exemple Télécom SA', fonction: 'Chef de projet' });
    soumettre(el);
    const req = http.expectOne({ method: 'POST', url: '/api/admin/utilisateurs' });
    expect(req.request.body).toEqual(
      expect.objectContaining({
        role: 'ENCADRANT_EXTERNE',
        entreprise: 'Exemple Télécom SA',
        fonction: 'Chef de projet',
        departementId: null,
        matricule: null,
      }),
    );
    req.flush({ ...enseignant, id: 9, role: 'ENCADRANT_EXTERNE' });
    await fixture.whenStable();
    expect(fermer).toHaveBeenCalled();
    http.verify();
  });
});
