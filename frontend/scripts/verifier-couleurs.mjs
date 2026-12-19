// Vérifie qu'aucun composant n'écrit une couleur en dur (US-62) : les couleurs viennent des
// jetons de src/styles/_jetons.scss, seul fichier autorisé avec la palette générée.
import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const COULEUR = /#[0-9a-f]{3,8}\b|\brgba?\(|\bhsla?\(/gi;
const fautes = [];

function parcourir(dossier) {
  for (const entree of readdirSync(dossier, { withFileTypes: true })) {
    const chemin = join(dossier, entree.name);
    if (entree.isDirectory()) parcourir(chemin);
    else if (/\.(scss|css|html|ts)$/.test(entree.name)) {
      readFileSync(chemin, 'utf8')
        .split('\n')
        .forEach((ligne, i) => {
          if (COULEUR.test(ligne)) fautes.push(`${chemin}:${i + 1}: ${ligne.trim()}`);
          COULEUR.lastIndex = 0;
        });
    }
  }
}

parcourir('src/app');
if (fautes.length) {
  console.error(`Couleurs écrites en dur (utiliser une variable --pfe-*) :\n${fautes.join('\n')}`);
  process.exit(1);
}
console.log('Aucune couleur écrite en dur dans src/app.');
