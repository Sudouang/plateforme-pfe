import { genererCreneaux, heure, minutes, nombreDeJours } from './creneaux';
import { ReglagesPeriode } from './periodes.api';

/** Lundi 4 janvier 2027 au dimanche 10 janvier 2027. */
const SEMAINE: ReglagesPeriode = {
  dateDebut: '2027-01-04',
  dateFin: '2027-01-10',
  heureDebut: '08:00',
  heureFin: '17:00',
  dureeMinutes: 45,
  jours: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
  pauseDebut: null,
  pauseFin: null,
};

describe('genererCreneaux (US-39)', () => {
  it('donne 12 créneaux de 45 min par jour ouvré, comme le serveur', () => {
    const plages = genererCreneaux(SEMAINE);
    expect(plages).toHaveLength(60);
    expect(plages[0]).toEqual({ date: '2027-01-04', debut: '08:00', fin: '08:45' });
    expect(plages[11]).toEqual({ date: '2027-01-04', debut: '16:15', fin: '17:00' });
    expect(plages.at(-1)!.date).toBe('2027-01-08');
  });

  it('sans pause, les créneaux se suivent sans trou', () => {
    const jour = genererCreneaux({ ...SEMAINE, dateFin: SEMAINE.dateDebut });
    jour.slice(1).forEach((p, i) => expect(p.debut).toBe(jour[i].fin));
  });

  it('avec une pause de midi, aucun créneau ne la chevauche', () => {
    const jour = genererCreneaux({
      ...SEMAINE,
      dateFin: SEMAINE.dateDebut,
      pauseDebut: '12:00',
      pauseFin: '13:00',
    });
    expect(jour.map((p) => p.debut)).toEqual([
      '08:00',
      '08:45',
      '09:30',
      '10:15',
      '11:00',
      '13:00',
      '13:45',
      '14:30',
      '15:15',
      '16:00',
    ]);
  });

  it('accepte le samedi et le dimanche', () => {
    const plages = genererCreneaux({ ...SEMAINE, jours: ['SATURDAY', 'SUNDAY'] });
    expect(new Set(plages.map((p) => p.date))).toEqual(new Set(['2027-01-09', '2027-01-10']));
  });

  it('ne donne rien tant que les réglages sont incomplets', () => {
    expect(genererCreneaux({ ...SEMAINE, dateDebut: '' })).toEqual([]);
    expect(genererCreneaux({ ...SEMAINE, dureeMinutes: 0 })).toEqual([]);
  });
});

describe('outils de calcul des créneaux', () => {
  it('convertit les heures', () => {
    expect(minutes('08:45')).toBe(525);
    expect(minutes('08:45:00')).toBe(525);
    expect(heure(525)).toBe('08:45');
  });

  it('compte les jours, bornes comprises', () => {
    expect(nombreDeJours('2027-01-04', '2027-01-04')).toBe(1);
    expect(nombreDeJours('2027-01-04', '2027-02-03')).toBe(31);
    expect(nombreDeJours('2027-01-05', '2027-01-04')).toBe(0);
    expect(nombreDeJours('', '2027-01-04')).toBe(0);
  });
});
