# Paires d'évaluation de l'US-57

Textes fictifs, écrits pour mesurer la ressemblance entre sujets.

- `sujets.csv` : 60 sujets ;
- `paires.csv` : 80 paires, en ordre mélangé ;
- `classement.csv` : les réponses de l'étudiant (33 oui, 47 non) et ses remarques, définitives.

L'étudiant classe chaque paire « trop proche » ou non, sans voir ni les scores ni l'origine des textes. L'origine
des paires et leur moitié (40 pour régler le seuil, 40 pour le vérifier) sont tirées d'avance dans une clé gardée
hors du dépôt jusqu'à la fin du classement. Aucun sujet n'est dans les deux moitiés. Empreinte SHA-256 de cette clé :

    7f586643cf77353b7495501b16076639f77513185aa0eba9cf8d9eb090a01bff

Empreinte SHA-256 du classeur rempli par l'étudiant, d'où vient `classement.csv` :

    84158e4a77831159347c5cec887d753894a2ab8e409e303484da36edd90649b1

## Règle de choix du seuil, écrite avant tout calcul

1. Le score d'une paire est calculé avec, comme sujets de référence, les 30 sujets de sa moitié.
2. Il y a alerte quand le score est supérieur ou égal au seuil.
3. Les seuils essayés vont de 1 % à 99 %, de 1 en 1.
4. Le seuil retenu a le meilleur F1 sur la première moitié. À égalité, c'est le plus bas : l'alerte ne bloque
   rien, un doublon manqué coûte donc plus cher qu'une fausse alerte.
5. Un poids ou une liste de mots ne peut changer qu'avec la première moitié, et chaque essai est noté ici.
6. Le calcul et le seuil sont enregistrés dans un commit avant d'ouvrir la seconde moitié. Celle-ci est mesurée
   une seule fois ; ensuite, ni le calcul ni le seuil ne changent.
7. La règle simple « même titre » (sans tenir compte des accents ni des majuscules) sert de comparaison.

F1 = 2 × trouvés ÷ (2 × trouvés + fausses alertes + manqués).

Une autre mesure (US-56) suivra la même règle : son seuil sur la première moitié, puis une mesure sur la seconde.

## Réglages essayés sur la première moitié

Calcul de départ : seuil 9 %, 10 doublons trouvés, 6 manqués, 3 fausses alertes, 21 paires bien laissées, soit
9 erreurs. Liste des essais et critère fixés après ce premier résultat, mais avant de lancer les essais : un réglage
n'est gardé que s'il fait au moins 2 erreurs de moins, car une seule paire d'écart peut venir du hasard.
| Réglage | Seuil | Trouvés | Manqués | Fausses alertes | Bien laissées | F1 | Erreurs |
|---|---|---|---|---|---|---|---|
| **Départ (gardé)** | 9 % | 10 | 6 | 3 | 21 | 0,690 | 9 |
| Titre compté 1 fois au lieu de 3 | 5 % | 12 | 4 | 9 | 15 | 0,649 | 13 |
| Titre compté 2 fois | 9 % | 10 | 6 | 3 | 21 | 0,690 | 9 |
| Mots courants dans 20 % des sujets supposés au lieu de 40 % | 8 % | 11 | 5 | 5 | 19 | 0,688 | 10 |
| 20 sujets supposés au lieu de 50 | 8 % | 10 | 6 | 4 | 20 | 0,667 | 10 |
| Terminaisons -ement, -age et -oir retirées aussi | 9 % | 10 | 6 | 3 | 21 | 0,690 | 9 |

Aucun essai ne remplit le critère : le calcul ne change pas et le seuil conseillé est **9 %**.

## Résultats au seuil de 9 %

La seconde moitié a été mesurée une seule fois, le 31 décembre 2026, après l'enregistrement du seuil (commit 5d66827).
`cle.csv` est la clé ouverte ce jour-là ; son empreinte est celle donnée plus haut.

| Moitié | Trouvés | Manqués | Fausses alertes | Bien laissées | Précision | Rappel | F1 |
|---|---|---|---|---|---|---|---|
| Première (réglage) | 10 | 6 | 3 | 21 | 76,9 % | 62,5 % | 0,690 |
| **Seconde (vérification)** | **10** | **7** | **3** | **20** | **76,9 %** | **58,8 %** | **0,667** |
| Seconde, sans la paire 23 (ligne ajoutée après la mesure) | 10 | 6 | 3 | 20 | 76,9 % | 62,5 % | 0,690 |

Le résultat principal est la ligne en gras. L'objectif fixé avant la mesure, retrouver 90 % des doublons, n'est pas
atteint.

Règle « même titre » : aucun doublon trouvé, dans aucune moitié (0 sur 16, puis 0 sur 17).

| Origine des paires | Première moitié | Seconde moitié |
|---|---|---|
| Sujet et copie légèrement modifiée | 5 trouvées sur 5 | 5 trouvées sur 5 |
| Sujet et reformulation | 4 trouvées sur 8 | 3 trouvées sur 8 |
| Copie et reformulation | 1 trouvée sur 3 | 2 trouvées sur 3 |
| Sujets voisins (même modèle de texte, autre objet) | 3 fausses alertes sur 3 | 3 fausses alertes sur 3 |
| Même domaine, sujets différents | 0 fausse alerte sur 11 | 0 fausse alerte sur 11 |
| Sans rapport | 0 fausse alerte sur 10 | 0 fausse alerte sur 9, 1 « oui » manqué (paire 23) |

La paire 23 (rendez-vous à l'hôpital et détection d'intrusions) est classée « oui » : erreur de saisie confirmée par
l'étudiant après la mesure, donc en connaissant les résultats. `classement.csv` ne change pas, et la paire compte comme un
doublon manqué dans le résultat principal.

## Limites

- Les textes sont fictifs : de vrais sujets sont plus variés et plus longs ou plus courts.
- 80 paires, dont 40 pour la vérification : une paire de plus ou de moins change le rappel d'environ 6 points.
- Une seule personne a classé les paires ; un second avis donnerait peut-être d'autres réponses.
- Les textes et le calcul ont été écrits par le même outil. Seul le classement est indépendant.
- Les paires contiennent beaucoup plus de doublons (41 %) que la réalité. Entre les 30 sujets de la première moitié,
  24 des 435 paires possibles dépassent 9 %, dont 13 classées. Les fausses alertes augmenteront donc avec le nombre
  de sujets en base.
- Le calcul compare des mots : une reformulation avec d'autres mots lui échappe, et deux sujets voisins écrits sur le
  même modèle déclenchent une alerte.
