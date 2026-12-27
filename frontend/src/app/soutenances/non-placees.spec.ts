import { conseils, trier } from './non-placees';
import { CauseNonPlacement, CreneauxBloques, NonPlaceeVue } from './planning.api';

function nonPlacee(
  cause: CauseNonPlacement | null,
  repartition: CreneauxBloques[],
  vousEtesEncadrant = false,
): NonPlaceeVue {
  return {
    projet: {
      sujet: 'Supervision réseau',
      etudiants: ['Nour Youssouf'],
      encadrant: 'Hawa Ahmat',
      encadrantExterne: false,
    },
    motif: 'Constat.',
    cause,
    blocagePrincipal: repartition.find((r) => r.blocage !== 'LIBRE')?.blocage ?? null,
    repartition,
    vousEtesEncadrant,
    projetId: 1,
    abandonne: false,
  };
}

const textes = (n: NonPlaceeVue, admin = false) => conseils(n, 'RT', admin).map((c) => c.texte);

describe('Conseils pour une soutenance non placée (US-43)', () => {
  it('demande à l’encadrant ses disponibilités et prévient que modifier la période supprime le brouillon', () => {
    const n = nonPlacee('ENCADRANT_INDISPONIBLE', [
      { blocage: 'ENCADRANT_INDISPONIBLE', creneaux: 20 },
    ]);
    const liste = conseils(n, 'RT', false);

    expect(liste[0].texte).toContain("Demandez à Hawa Ahmat, l'encadrant");
    expect(liste[0].lien).toBeUndefined();
    expect(liste[1].texte).toContain(
      'Modifier la période supprime ce brouillon : il faudra le générer à nouveau.',
    );
    expect(liste[1].lien).toEqual({
      route: '/soutenances/periodes',
      libelle: 'Modifier la période de RT',
    });
  });

  it('propose ses propres disponibilités à l’encadrant connecté', () => {
    const n = nonPlacee(
      'ENCADRANT_PRIS_AILLEURS',
      [{ blocage: 'ENCADRANT_PRIS_AILLEURS', creneaux: 3 }],
      true,
    );

    expect(conseils(n, 'RT', false)[0].lien).toEqual({
      route: '/soutenances/disponibilites',
      libelle: 'Saisir mes disponibilités',
    });
  });

  it('ne donne le lien des salles qu’à l’administrateur', () => {
    const n = nonPlacee('SALLES_PRISES_AILLEURS', [
      { blocage: 'SALLES_PRISES_AILLEURS', creneaux: 4 },
    ]);

    const responsable = conseils(n, 'RT', false);
    expect(responsable[0].texte).toBe(
      "Demandez à l'administrateur d'ajouter ou de réactiver une salle.",
    );
    expect(responsable[0].lien).toBeUndefined();
    expect(conseils(n, 'RT', true)[0].lien).toEqual({
      route: '/admin/salles',
      libelle: 'Gérer les salles',
    });
  });

  it('ouvre la liste des jurés autorisés pour des jurés insuffisants', () => {
    const n = nonPlacee('JURES_INSUFFISANTS', [{ blocage: 'JURES_INSUFFISANTS', creneaux: 2 }]);

    expect(conseils(n, 'RT', false)).toEqual([
      expect.objectContaining({ jures: true, texte: expect.stringContaining('jurés autorisés') }),
    ]);
  });

  it('suit le blocage le plus fréquent, pas la dernière étape', () => {
    const n = nonPlacee('JURES_INSUFFISANTS', [
      { blocage: 'ENCADRANT_INDISPONIBLE', creneaux: 19 },
      { blocage: 'JURES_INSUFFISANTS', creneaux: 1 },
    ]);
    // La cause démontrée vient du serveur ; le conseil suit le blocage principal.
    expect(textes(n)[0]).toContain('de déclarer des disponibilités supplémentaires');
  });

  it('pour une concurrence, propose aussi à l’encadrant pris d’ajouter des disponibilités', () => {
    const n = nonPlacee('CONCURRENCE', [
      { blocage: 'SALLES_PRISES_BROUILLON', creneaux: 3 },
      { blocage: 'ENCADRANT_PRIS_BROUILLON', creneaux: 1 },
    ]);

    expect(textes(n)).toEqual([
      "Demandez à l'administrateur d'ajouter ou de réactiver une salle.",
      expect.stringContaining('Élargissez la période'),
      expect.stringContaining('Demandez à Hawa Ahmat'),
    ]);
    const sansEncadrant = nonPlacee('CONCURRENCE', [
      { blocage: 'JURES_PRIS_BROUILLON', creneaux: 2 },
    ]);
    expect(conseils(sansEncadrant, 'RT', false)).toHaveLength(1);
  });

  it('ne répète pas le conseil à l’encadrant quand il est déjà le principal', () => {
    const n = nonPlacee('CONCURRENCE', [{ blocage: 'ENCADRANT_PRIS_BROUILLON', creneaux: 2 }]);

    expect(textes(n)).toEqual([expect.stringContaining('Demandez à Hawa Ahmat')]);
  });

  it('pour une place encore libre, conseille seulement de générer à nouveau', () => {
    const n = nonPlacee('PLACE_ENCORE_LIBRE', [
      { blocage: 'LIBRE', creneaux: 1 },
      { blocage: 'JURES_PRIS_BROUILLON', creneaux: 5 },
    ]);

    expect(textes(n)).toEqual([expect.stringContaining('Générez à nouveau le brouillon')]);
  });

  it('ne conseille rien pour un planning généré avant le diagnostic', () => {
    expect(conseils(nonPlacee(null, []), 'RT', true)).toEqual([]);
  });

  it('met les causes démontrées en premier', () => {
    const ancienne = nonPlacee(null, []);
    const concurrence = nonPlacee('CONCURRENCE', [
      { blocage: 'JURES_PRIS_BROUILLON', creneaux: 1 },
    ]);
    const libre = nonPlacee('PLACE_ENCORE_LIBRE', [{ blocage: 'LIBRE', creneaux: 1 }]);
    const bloquee = nonPlacee('JURES_INSUFFISANTS', [
      { blocage: 'JURES_INSUFFISANTS', creneaux: 1 },
    ]);

    expect(trier([ancienne, concurrence, libre, bloquee])).toEqual([
      bloquee,
      concurrence,
      libre,
      ancienne,
    ]);
  });
});
