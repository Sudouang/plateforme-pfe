# Mesures : glouton et Timefold (US-47)

Ce dossier garde la comparaison mesurée des deux algorithmes de planification des soutenances,
pour qu'on puisse la relire et la refaire. Toutes les données sont fictives, produites par
`JeuxPlanning` (aucune donnée réelle d'étudiant ou d'enseignant).

| Fichier | Contenu |
|---|---|
| `comparaison-algorithmes.csv` | Le CSV brut : une ligne par exécution, conditions de chaque session en tête (lignes `#`) |
| `tableau.md` | Les tableaux du mémoire, calculés à partir du CSV |
| `graphique-gain.svg`, `.png` | Gain de Timefold sur le glouton selon le réglage, par taille |
| `graphique-penalites.svg`, `.png` | Variation de chaque pénalité pondérée à 25 s, par taille |
| `mesurer.sh` | La commande qui lance la mesure |
| `graphiques.py` | Le script qui lit le CSV et écrit le tableau et les graphiques |

## Ce qui est mesuré

- **Jeux** : pour 20, 50 et 100 soutenances, 5 jeux fictifs (graines de jeu 42 à 46) ; en
  complément, le jeu difficile (50 projets, chaque enseignant libre deux demi-journées sur dix,
  graine 42).
- **Glouton** : déterministe ; un seul résultat par jeu, chronométré 5 fois (durée médiane).
- **Timefold** : 3 graines (1 à 3) et 4 réglages par jeu :
  - `timefold-5s`, `timefold-10s`, `timefold-25s` : la limite vaut pour le **solveur seul**
    (`SolveurTimefold.resoudre(probleme, TerminationConfig)`), sans arrêt « sans amélioration » ;
  - `production` : le réglage de l'application, dont les 25 s **comprennent le glouton**, avec un
    arrêt après 10 s sans amélioration.

  La durée écrite comprend toujours le glouton, qui sert de point de départ à Timefold.
- **Colonnes** : soutenances placées, violations des contraintes dures (C-01 à C-06), pénalités
  C-07 à C-10 avant pondération, total pondéré (poids H-20), plancher de C-07, résultat identique
  ou non à celui du glouton, durée en ms.

## Méthode

- **Timefold ne peut pas faire moins bien que le glouton** : il part de sa solution, et un filet de
  sécurité garde celle du glouton si Timefold fait moins bien. La mesure dit donc de combien il
  améliore, et à quel prix en temps.
- **Comparer deux plannings** : d'abord les violations, puis le nombre de soutenances placées, puis,
  à égalité seulement, le total (`BilanPlanning.DU_MEILLEUR`). Un gain en points n'est calculé
  qu'entre deux plannings qui placent autant de soutenances ; pas de pourcentage d'un total nul ou
  négatif (C-08 peut être négatif).
- **Plancher de C-07** : C-07 est une somme de carrés, dont le minimum n'est pas zéro ; un
  pourcentage du total sous-estime donc ce qui reste à gagner. `PlancherEquilibre` calcule un
  plancher prouvé pour les soutenances placées ; « C-07 au-dessus du plancher » le complète.
- **Exécutions non indépendantes** : les 15 exécutions d'une taille viennent de 5 jeux ; le tableau
  « jeu par jeu » sépare ce qui vient du jeu de ce qui vient de la graine.
- **Ordre mélangé** par une graine d'ordre écrite dans le CSV, pour que la chaleur du processeur ne
  pénalise pas toujours le même réglage.
- **Chauffe** : chaque instance de Timefold est préparée par `echauffer()` avant toute mesure, puis
  quelques exécutions (phase `chauffe` dans le CSV) chauffent la JVM ; elles sont exclues des
  résultats.
- **Reprise** : chaque ligne est écrite tout de suite ; relancer `mesurer.sh` avec le même CSV
  reprend sans refaire les lignes déjà écrites, dans le même ordre.

## Refaire la mesure

Ordinateur sur secteur, rien d'autre de lourd en même temps (ni build, ni navigateur, ni
conteneurs `backend` et `frontend`), puis, depuis la racine du dépôt :

```bash
docs/mesures/mesurer.sh /tmp/essai.csv 6     # essai court de 6 mesures, à regarder d'abord
docs/mesures/mesurer.sh                        # mesure complète, environ 55 min
python3 docs/mesures/graphiques.py             # tableau.md et les deux SVG
for f in graphique-gain:600 graphique-penalites:656; do   # nom:hauteur du SVG (largeur 720)
  google-chrome --headless --hide-scrollbars --window-size=720,${f#*:} --force-device-scale-factor=2 \
    --screenshot="docs/mesures/${f%%:*}.png" "file://$PWD/docs/mesures/${f%%:*}.svg"
done
```

`mesurer.sh` lance la mesure dans une unité systemd de l'utilisateur, limitée à 1 800 Mo (JVM de
test à `-Xmx1g`), sans l'agent JaCoCo, et empêche la mise en veille pendant la mesure seulement.
La mesure n'est jamais lancée par la CI : `ComparaisonAlgorithmesTest` ne s'exécute qu'avec
`-Dcomparaison=true`.

## Limites

- Données fictives, une seule machine : les durées et les gains ne valent que pour ces jeux.
- Les poids des contraintes souples (1, 2, 4, 1) sont une hypothèse (H-20), à confirmer auprès de
  l'INSTA ; d'autres poids donneraient d'autres gains.
- La mesure porte sur le calcul seul, sans base de données ; la génération de 100 soutenances avec
  PostgreSQL reste à mesurer au sprint 9.
