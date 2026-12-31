import { registerLocaleData } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { MesJalons as Suivi } from './jalons.api';
import { joursAvant, MesJalons, refus, taille } from './mes-jalons';
import { RelectureDialog } from './relecture-dialog';

registerLocaleData(localeFr);

function dans(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() + n);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

const suivi: Suivi = {
  annee: '2026-2027',
  filieres: [
    {
      code: 'RT',
      nom: 'Réseaux et télécommunications',
      jalons: [
        { id: 1, nom: 'Cahier des charges', dateLimite: dans(-5), passe: true },
        { id: 2, nom: 'Conception', dateLimite: dans(12), passe: false },
        { id: 3, nom: 'Rapport final', dateLimite: dans(40), passe: false },
      ],
      projets: [
        {
          id: 7,
          titre: "Supervision d'un réseau",
          etudiants: 'Ali Haggar et Fatimé Ahmat',
          livrables: [
            {
              id: 31,
              jalonId: 1,
              version: 2,
              nomFichier: 'cdc-v2.pdf',
              format: 'PDF',
              taille: 1_468_006,
              deposePar: 'Fatimé Ahmat',
              deposeLe: '2026-12-10T09:30:00Z',
              enRetard: true,
              statut: 'EN_ATTENTE',
              commentaire: null,
              reluPar: null,
              reluLe: null,
            },
            {
              id: 30,
              jalonId: 1,
              version: 1,
              nomFichier: 'cdc.pdf',
              format: 'PDF',
              taille: 800_000,
              deposePar: 'Ali Haggar',
              deposeLe: '2026-12-01T09:30:00Z',
              enRetard: false,
              statut: 'A_REVOIR',
              commentaire: 'Ajoutez les cas d’utilisation.',
              reluPar: 'Hawa Ahmat',
              reluLe: '2026-12-03T10:00:00Z',
            },
          ],
        },
      ],
    },
  ],
};

describe('MesJalons', () => {
  let http: HttpTestingController;
  let dernier: ComponentFixture<MesJalons>;

  function ouvrir(role: string, s: Suivi) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: LOCALE_ID, useValue: 'fr' },
        { provide: AuthService, useValue: { utilisateur: signal({ role }) } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(MesJalons);
    fixture.detectChanges();
    http.expectOne('/api/jalons/mes-jalons').flush(s);
    fixture.detectChanges();
    dernier = fixture;
    return fixture.nativeElement as HTMLElement;
  }
  afterEach(() => http.verify());

  it('montre à l’étudiant la prochaine échéance de sa filière', () => {
    const el = ouvrir('ETUDIANT', suivi);
    expect(el.textContent).toContain('Les échéances de votre projet');
    expect(el.textContent).toContain("Supervision d'un réseau");
    expect(el.textContent).not.toContain('Ali Haggar');
    const lignes = el.querySelectorAll('ol.jalons > li');
    expect(lignes.length).toBe(3);
    expect(lignes[0].textContent).toContain('cdc-v2.pdf');
    expect(lignes[0].textContent).toContain('v2 · 1,4 Mo');
    expect(lignes[0].textContent).toContain('par Fatimé Ahmat');
    expect(lignes[0].textContent).toContain('2 versions');
    expect(lignes[0].textContent).toContain('En retard');
    expect(lignes[0].textContent).toContain('Nouvelle version');
    expect(lignes[1].querySelector('app-etiquette.aucun-depot')?.textContent).toContain(
      'Aucun livrable déposé',
    );
    expect(lignes[1].querySelector('button.deposer')?.textContent).toContain('Déposer');
    expect(lignes[0].classList).toContain('passe');
    expect(lignes[0].textContent).toContain('Date passée');
    expect(lignes[1].classList).toContain('prochain');
    expect(lignes[1].textContent).toContain('Prochaine échéance, dans 12 jours');
    expect(lignes[2].textContent).not.toContain('Prochaine');
  });

  it('signale « En retard » un jalon passé sans aucun dépôt, mais pas le jour de l’échéance', () => {
    const sansDepot: Suivi = {
      annee: '2026-2027',
      filieres: [
        {
          ...suivi.filieres[0],
          jalons: [
            { id: 4, nom: 'Maquettes', dateLimite: dans(-1), passe: true },
            { id: 5, nom: 'Conception', dateLimite: dans(0), passe: false },
            { id: 6, nom: 'Rapport final', dateLimite: dans(40), passe: false },
          ],
          projets: [{ ...suivi.filieres[0].projets[0], livrables: [] }],
        },
      ],
    };
    for (const role of ['ETUDIANT', 'ENSEIGNANT']) {
      TestBed.resetTestingModule();
      const lignes = ouvrir(role, sansDepot).querySelectorAll('ol.jalons > li');
      const retard = (li: Element) => li.querySelector('.depot app-etiquette.retard');
      expect(retard(lignes[0])?.textContent).toContain('En retard');
      expect(lignes[0].querySelector('app-etiquette.aucun-depot')).not.toBeNull();
      // Le jour de l’échéance, le dépôt est encore à temps : la ligne est la prochaine échéance.
      expect(retard(lignes[1])).toBeNull();
      expect(lignes[1].textContent).toContain("Prochaine échéance, aujourd'hui");
      expect(retard(lignes[2])).toBeNull();
    }
  });

  it('ne compte pas en retard un jalon passé avant la reprise du projet (US-80)', () => {
    const repris = (reprisLe: string): Suivi => ({
      annee: '2026-2027',
      filieres: [
        {
          ...suivi.filieres[0],
          jalons: [{ id: 4, nom: 'Maquettes', dateLimite: dans(-3), passe: true }],
          projets: [{ ...suivi.filieres[0].projets[0], livrables: [], reprisLe }],
        },
      ],
    });
    const el = ouvrir('ETUDIANT', repris(dans(-1)));
    expect(el.textContent).toContain('Passé avant la reprise');
    expect(el.querySelector('app-etiquette.retard')).toBeNull();
    TestBed.resetTestingModule();
    // Repris le jour de l'échéance : elle compte.
    expect(
      ouvrir('ETUDIANT', repris(dans(-3))).querySelector('app-etiquette.retard'),
    ).not.toBeNull();
  });

  it('montre à l’encadrant ses projets, et les filières sans jalons', () => {
    const el = ouvrir('ENSEIGNANT', {
      ...suivi,
      filieres: [{ code: 'GL', nom: 'Génie logiciel', jalons: [], projets: [] }, ...suivi.filieres],
    });
    expect(el.textContent).toContain('des projets que vous encadrez');
    expect(el.textContent).toContain('Ali Haggar et Fatimé Ahmat');
    expect(el.textContent).toContain("n'a pas encore fixé les jalons");
  });

  it('signale l’absence de projet ou de filière', () => {
    expect(ouvrir('ENCADRANT_EXTERNE', { annee: '2026-2027', filieres: [] }).textContent).toContain(
      "Vous n'encadrez aucun projet cette année.",
    );
  });

  it('dit à celui qui a déjà soutenu qu’il n’a pas de jalons (US-80)', () => {
    expect(ouvrir('ETUDIANT', { annee: '2026-2027', filieres: [] }).textContent).toContain(
      "vous n'avez pas de jalons cette année",
    );
  });

  it('dépose un livrable et l’ajoute en tête des versions', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const champ = el.querySelectorAll<HTMLInputElement>('input[type=file]')[1];
    const pdf = new File(['%PDF-1.7'], 'conception.pdf', { type: 'application/pdf' });
    Object.defineProperty(champ, 'files', { value: [pdf] });
    champ.dispatchEvent(new Event('change'));
    const requete = http.expectOne('/api/livrables/jalons/2');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toBe(pdf);
    expect(requete.request.headers.get('Content-Type')).toBe('application/octet-stream');
    expect(requete.request.headers.get('X-Nom-Fichier')).toBe('conception.pdf');
    requete.flush({
      id: 40,
      jalonId: 2,
      version: 1,
      nomFichier: 'conception.pdf',
      format: 'PDF',
      taille: 8,
      deposePar: 'Ali Haggar',
      deposeLe: new Date().toISOString(),
      enRetard: false,
      statut: 'EN_ATTENTE',
      commentaire: null,
      reluPar: null,
      reluLe: null,
    });
    dernier.detectChanges();
    const ligne = el.querySelectorAll('ol.jalons > li')[1];
    expect(ligne.textContent).toContain('conception.pdf');
    expect(ligne.textContent).toContain('Nouvelle version');
  });

  it('refuse un fichier ni PDF ni ZIP sans l’envoyer', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const champ = el.querySelectorAll<HTMLInputElement>('input[type=file]')[1];
    Object.defineProperty(champ, 'files', { value: [new File(['x'], 'rapport.docx')] });
    champ.dispatchEvent(new Event('change'));
    http.expectNone('/api/livrables/jalons/2');
    expect(document.body.textContent).toContain('Seuls les fichiers PDF ou ZIP sont acceptés.');
  });

  it('télécharge la dernière version', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const lien = el.querySelector('button.fichier') as HTMLButtonElement;
    expect(lien.textContent).toContain('cdc-v2.pdf');
    expect(el.textContent).toContain("Supervision d'un réseau");
    expect(el.querySelector('button.deposer')).toBeNull();
    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    lien.click();
    const requete = http.expectOne('/api/livrables/31/fichier');
    expect(requete.request.responseType).toBe('blob');
    requete.flush(new Blob(['%PDF']));
  });

  it('déplie l’historique des versions et télécharge une version précédente', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const bouton = el.querySelector('button.historique') as HTMLButtonElement;
    expect(bouton.textContent).toContain('Historique (2 versions)');
    expect(bouton.getAttribute('aria-expanded')).toBe('false');
    expect(el.querySelector('.versions table')).toBeNull();

    bouton.click();
    dernier.detectChanges();
    expect(bouton.getAttribute('aria-expanded')).toBe('true');
    // US-68 : tableau de la charte dans une zone qui défile seule sur un écran étroit.
    const zone = el.querySelector('.versions.defilement') as HTMLElement;
    expect(bouton.getAttribute('aria-controls')).toBe(zone.id);
    const table = zone.querySelector('table.tableau') as HTMLTableElement;
    const rangees = table.querySelectorAll('tbody tr');
    expect(rangees.length).toBe(2);
    expect(rangees[0].textContent).toContain('v2');
    expect(rangees[0].textContent).toContain('Fatimé Ahmat');
    expect(rangees[0].querySelector('.retard')).not.toBeNull();
    expect(rangees[1].textContent).toContain('v1');
    expect(rangees[1].textContent).toContain('cdc.pdf');
    expect(rangees[1].textContent).toContain('781 Ko');
    expect(rangees[1].querySelector('.retard')).toBeNull();
    expect(table.querySelector('button.supprimer')).toBeNull();

    URL.createObjectURL = () => 'blob:x';
    URL.revokeObjectURL = () => undefined;
    (rangees[1].querySelector('button.fichier') as HTMLButtonElement).click();
    http.expectOne('/api/livrables/30/fichier').flush(new Blob(['%PDF']));

    bouton.click();
    dernier.detectChanges();
    expect(el.querySelector('.versions table')).toBeNull();
  });

  it('montre à l’étudiant le statut et le commentaire de l’encadrant', () => {
    const relue: Suivi = structuredClone(suivi);
    Object.assign(relue.filieres[0].projets[0].livrables[0], {
      statut: 'A_REVOIR',
      commentaire: 'Complétez le diagramme de classes.\nAjoutez la bibliographie.',
      reluPar: 'Hawa Ahmat',
      reluLe: '2026-12-12T08:00:00Z',
    });
    const el = ouvrir('ETUDIANT', relue);
    const ligne = el.querySelectorAll('ol.jalons > li')[0];
    expect(ligne.querySelector('.statut[data-etat="attention"]')?.textContent).toContain(
      'À revoir',
    );
    expect(ligne.querySelector('.relecture')?.textContent).toContain(
      'Relu par Hawa Ahmat le 12 déc. 2026',
    );
    expect(ligne.querySelector('.relecture blockquote')?.textContent).toContain(
      'Complétez le diagramme de classes.',
    );
    expect(ligne.querySelector('button.relire')).toBeNull();
    // Le jalon suivant n'a pas de livrable, donc pas de statut.
    expect(
      el.querySelectorAll('ol.jalons > li')[1].querySelector('.statut[data-etat="info"]'),
    ).toBeNull();
  });

  it('indique la relecture de chaque version dans l’historique', () => {
    const el = ouvrir('ETUDIANT', suivi);
    (el.querySelector('button.historique') as HTMLButtonElement).click();
    dernier.detectChanges();
    const rangees = el.querySelectorAll('.versions table tbody tr');
    expect(rangees[0].textContent).toContain('En attente de relecture');
    expect(rangees[1].querySelector('.statut[data-etat="attention"]')?.textContent).toContain(
      'À revoir',
    );
    expect(rangees[1].querySelector('.statut[data-etat="attention"]')?.getAttribute('title')).toBe(
      'Ajoutez les cas d’utilisation.',
    );
  });

  it('l’encadrant relit la dernière version et la page affiche son statut', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const ligne = el.querySelectorAll('ol.jalons > li')[0];
    expect(ligne.querySelector('.statut[data-etat="info"]')?.textContent).toContain(
      'En attente de relecture',
    );
    const bouton = ligne.querySelector('button.relire') as HTMLButtonElement;
    expect(bouton.textContent).toContain('Relire');
    expect(bouton.getAttribute('aria-label')).toBe('Relire la version 2 de Cahier des charges');
    const relue = {
      ...suivi.filieres[0].projets[0].livrables[0],
      statut: 'A_REVOIR' as const,
      commentaire: 'Complétez le diagramme de classes.',
      reluPar: 'Hawa Ahmat',
      reluLe: '2026-12-17T10:00:00Z',
    };
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(relue) } as never);

    bouton.click();
    dernier.detectChanges();
    expect(dialogue.open).toHaveBeenCalledWith(RelectureDialog, {
      data: {
        livrable: suivi.filieres[0].projets[0].livrables[0],
        jalon: 'Cahier des charges',
        projet: "Supervision d'un réseau",
      },
    });
    expect(ligne.querySelector('.statut[data-etat="attention"]')?.textContent).toContain(
      'À revoir',
    );
    expect(bouton.textContent).toContain('Modifier la relecture');
    expect(ligne.querySelector('.relecture blockquote')?.textContent).toContain(
      'Complétez le diagramme de classes.',
    );
    expect(document.body.textContent).toContain(
      'Version 2 marquée « À revoir ». Le groupe est prévenu par e-mail.',
    );
  });

  it('ne change rien quand l’encadrant ferme la relecture sans enregistrer', () => {
    const el = ouvrir('ENSEIGNANT', suivi);
    const dialogue = TestBed.inject(MatDialog);
    vi.spyOn(dialogue, 'open').mockReturnValue({ afterClosed: () => of(undefined) } as never);
    (el.querySelector('button.relire') as HTMLButtonElement).click();
    dernier.detectChanges();
    expect(el.querySelector('ol.jalons > li .statut[data-etat="info"]')).not.toBeNull();
  });

  it('n’affiche pas d’historique pour une seule version', () => {
    const el = ouvrir('ETUDIANT', suivi);
    const lignes = el.querySelectorAll('ol.jalons > li');
    expect(lignes[0].querySelector('button.historique')).not.toBeNull();
    expect(lignes[1].querySelector('button.historique')).toBeNull();
  });

  it('vérifie le fichier et affiche sa taille', () => {
    expect(refus(new File(['%PDF'], 'a.PDF'))).toBeNull();
    expect(refus(new File(['PK'], 'a.zip'))).toBeNull();
    expect(refus(new File(['x'], 'a.docx'))).toContain('PDF ou ZIP');
    expect(refus(new File([], 'a.pdf'))).toBe('Le fichier est vide.');
    const gros = new File(['x'], 'gros.pdf');
    Object.defineProperty(gros, 'size', { value: 20 * 1024 * 1024 + 1 });
    expect(refus(gros)).toBe('Le fichier dépasse 20 Mo.');
    expect(taille(500)).toBe('1 Ko');
    expect(taille(850 * 1024)).toBe('850 Ko');
    expect(taille(1_468_006)).toBe('1,4 Mo');
  });

  it('compte les jours avant une échéance', () => {
    const maintenant = new Date(2026, 11, 17, 23, 30);
    expect(joursAvant('2026-12-17', maintenant)).toBe(0);
    expect(joursAvant('2026-12-18', maintenant)).toBe(1);
    expect(joursAvant('2027-01-16', maintenant)).toBe(30);
  });
});
