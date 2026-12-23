import { Jour, ReglagesPeriode } from './periodes.api';

/** Jours de Date.getUTCDay() (0 = dimanche) dans la notation du serveur. */
const JOURS_UTC: Jour[] = [
  'SUNDAY',
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
];

export interface PlageHoraire {
  date: string;
  debut: string;
  fin: string;
}

/** « 08:00 » ou « 08:00:00 » → minutes depuis minuit. */
export function minutes(heure: string): number {
  const [h, m] = heure.split(':').map(Number);
  return h * 60 + m;
}

/** Minutes depuis minuit → « 08:00 ». */
export function heure(total: number): string {
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
}

/**
 * Aperçu des créneaux d'une période, calculé comme le serveur (US-39) : pour chaque jour retenu,
 * des créneaux qui se suivent sans pause et finissent au plus tard à l'heure de fin ; un créneau
 * qui chevaucherait la pause de midi commence à la fin de la pause. Le serveur reste seul juge.
 */
export function genererCreneaux(r: ReglagesPeriode): PlageHoraire[] {
  const plages: PlageHoraire[] = [];
  if (!r.dateDebut || !r.dateFin || !r.heureDebut || !r.heureFin || !(r.dureeMinutes > 0)) {
    return plages;
  }
  const fin = minutes(r.heureFin);
  const pause =
    r.pauseDebut && r.pauseFin ? { debut: minutes(r.pauseDebut), fin: minutes(r.pauseFin) } : null;
  const dernierJour = Date.parse(`${r.dateFin}T00:00:00Z`);
  for (let t = Date.parse(`${r.dateDebut}T00:00:00Z`); t <= dernierJour; t += 86_400_000) {
    const jour = new Date(t);
    if (!r.jours.includes(JOURS_UTC[jour.getUTCDay()])) {
      continue;
    }
    const date = jour.toISOString().slice(0, 10);
    let debut = minutes(r.heureDebut);
    while (debut + r.dureeMinutes <= fin) {
      const finCreneau = debut + r.dureeMinutes;
      if (pause && debut < pause.fin && pause.debut < finCreneau) {
        debut = pause.fin;
        continue;
      }
      plages.push({ date, debut: heure(debut), fin: heure(finCreneau) });
      debut = finCreneau;
    }
  }
  return plages;
}

/** Nombre de jours d'une période, bornes comprises (0 si les dates manquent ou s'inversent). */
export function nombreDeJours(dateDebut: string, dateFin: string): number {
  if (!dateDebut || !dateFin) {
    return 0;
  }
  const ecart =
    (Date.parse(`${dateFin}T00:00:00Z`) - Date.parse(`${dateDebut}T00:00:00Z`)) / 86_400_000;
  return ecart < 0 ? 0 : ecart + 1;
}
