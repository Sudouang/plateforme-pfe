// Police d'icônes réduite (US-63) : seules les icônes Material Symbols utilisées par l'application.
//
//   node scripts/icones.mjs verifier  → échoue si une icône utilisée manque dans scripts/icones.json
//                                        (lancé par la CI, sans accès à Internet).
//   node scripts/icones.mjs generer   → met à jour scripts/icones.json et télécharge la police
//                                        réduite dans public/polices/material-symbols/ (développeur,
//                                        une fois après l'ajout d'une icône ; le fichier est commité).
//
// Une icône est « utilisée » si elle figure dans <mat-icon>nom</mat-icon>, entre apostrophes dans
// une expression <mat-icon>{{ … ? 'a' : 'b' }}</mat-icon>, dans une entrée « icone: 'nom' », ou dans
// l'attribut icone="nom" ou [icone]="… 'nom' …" d'un composant partagé de src/app/commun (US-64).
import { readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const LISTE = 'scripts/icones.json';
const POLICE = 'public/polices/material-symbols/material-symbols-outlined.woff2';
const STYLE = 'opsz,wght,FILL,GRAD@24,400,0,0';

function fichiers(dossier) {
  return readdirSync(dossier, { withFileTypes: true }).flatMap((e) =>
    e.isDirectory() ? fichiers(join(dossier, e.name)) : [join(dossier, e.name)],
  );
}

export function iconesUtilisees(dossier = 'src/app') {
  const noms = new Set();
  for (const chemin of fichiers(dossier).filter(
    (f) => /\.(html|ts)$/.test(f) && !f.endsWith('.spec.ts'),
  )) {
    const texte = readFileSync(chemin, 'utf8');
    for (const [, contenu] of texte.matchAll(/<mat-icon[^>]*>([\s\S]*?)<\/mat-icon>/g)) {
      if (contenu.includes('{{')) {
        for (const [, nom] of contenu.matchAll(/'([a-z0-9_]+)'/g)) noms.add(nom);
      } else if (/^\s*[a-z0-9_]+\s*$/.test(contenu)) {
        noms.add(contenu.trim());
      }
    }
    for (const [, nom] of texte.matchAll(/\bicone:\s*'([a-z0-9_]+)'/g)) noms.add(nom);
    for (const [, nom] of texte.matchAll(/\sicone="([a-z0-9_]+)"/g)) noms.add(nom);
    for (const [, expression] of texte.matchAll(/\[icone\]="([^"]*)"/g)) {
      for (const [, nom] of expression.matchAll(/'([a-z0-9_]+)'/g)) noms.add(nom);
    }
  }
  return [...noms].sort();
}

async function generer() {
  const noms = iconesUtilisees();
  writeFileSync(LISTE, JSON.stringify(noms, null, 2) + '\n');
  // Google Fonts découpe la police aux seules icônes demandées (noms triés par ordre alphabétique).
  const url =
    `https://fonts.googleapis.com/css2?family=Material+Symbols+Outlined:${STYLE}` +
    `&icon_names=${noms.join(',')}&display=block`;
  // Un navigateur récent reçoit du woff2.
  const entete = {
    'User-Agent': 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/130.0 Safari/537.36',
  };
  const css = await (await fetch(url, { headers: entete })).text();
  const lien = css.match(/url\((https:[^)]+)\)/)?.[1];
  if (!lien) throw new Error(`Réponse inattendue de Google Fonts :\n${css}`);
  const police = Buffer.from(await (await fetch(lien, { headers: entete })).arrayBuffer());
  writeFileSync(POLICE, police);
  console.log(
    `${noms.length} icônes, police de ${(police.length / 1024).toFixed(1)} Ko : ${POLICE}`,
  );
}

function verifier() {
  const liste = new Set(JSON.parse(readFileSync(LISTE, 'utf8')));
  const manquantes = iconesUtilisees().filter((n) => !liste.has(n));
  if (manquantes.length) {
    console.error(
      `Icônes absentes de la police réduite : ${manquantes.join(', ')}\n` +
        'Lancer « npm run icones:generer » et commiter la police mise à jour.',
    );
    process.exit(1);
  }
  console.log(`Les ${liste.size} icônes utilisées sont dans la police réduite.`);
}

const commande = process.argv[2];
if (commande === 'generer') await generer();
else if (commande === 'verifier') verifier();
else {
  console.error('Usage : node scripts/icones.mjs generer|verifier');
  process.exit(2);
}
