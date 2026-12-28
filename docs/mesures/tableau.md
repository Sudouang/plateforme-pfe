# Comparaison du glouton et de Timefold (US-47)

Généré par `graphiques.py` à partir de `comparaison-algorithmes.csv` ; ne pas modifier à la main. Médiane [minimum – maximum] des exécutions de chaque ligne : pour une taille du critère, 5 jeux pour le glouton, 5 jeux × 3 graines pour Timefold ; pour le jeu difficile, 1 jeu et 3 graines. Poids C-07 à C-10 : 1 2 4 1 (H-20).

## Qualité et durée

| Jeux | Algorithme | Exécutions | Placées | Violations | Pénalité totale | Gain en points | Gain en % | Durée |
|---|---|---|---|---|---|---|---|---|
| 20 soutenances | Glouton | 5 | 20 | 0 | 747 [689 – 760] | — | — | 1 ms [1 – 2] |
| 20 soutenances | Timefold, 5 s | 15 | 20 | 0 | 614 [579 – 631] | 117 [94 – 153] | 15,8 % [13,2 – 20,3] | 5,0 s [5,0 – 5,0] |
| 20 soutenances | Timefold, 10 s | 15 | 20 | 0 | 592 [560 – 607] | 141 [114 – 174] | 18,9 % [16,0 – 23,1] | 10,0 s [10,0 – 10,0] |
| 20 soutenances | Timefold, 25 s | 15 | 20 | 0 | 564 [536 – 590] | 159 [137 – 198] | 22,1 % [19,3 – 26,1] | 25,0 s [25,0 – 25,0] |
| 20 soutenances | Timefold, production | 15 | 20 | 0 | 564 [536 – 588] | 159 [138 – 198] | 22,1 % [19,4 – 26,1] | 25,0 s [25,0 – 25,0] |
| 50 soutenances | Glouton | 5 | 50 | 0 | 2 920 [2 861 – 3 113] | — | — | 6 ms [5 – 8] |
| 50 soutenances | Timefold, 5 s | 15 | 50 | 0 | 2 809 [2 755 – 2 866] | 101 [88 – 254] | 3,5 % [3,1 – 8,2] | 5,0 s [5,0 – 5,0] |
| 50 soutenances | Timefold, 10 s | 15 | 50 | 0 | 2 765 [2 728 – 2 801] | 140 [121 – 322] | 4,8 % [4,2 – 10,3] | 10,0 s [10,0 – 10,0] |
| 50 soutenances | Timefold, 25 s | 15 | 50 | 0 | 2 688 [2 670 – 2 727] | 209 [182 – 396] | 7,2 % [6,4 – 12,7] | 25,0 s [25,0 – 25,0] |
| 50 soutenances | Timefold, production | 15 | 50 | 0 | 2 688 [2 670 – 2 729] | 211 [182 – 396] | 7,2 % [6,4 – 12,7] | 25,0 s [25,0 – 25,0] |
| 100 soutenances | Glouton | 5 | 100 | 0 | 9 500 [9 453 – 9 751] | — | — | 23 ms [16 – 25] |
| 100 soutenances | Timefold, 5 s | 15 | 100 | 0 | 9 393 [9 377 – 9 619] | 117 [59 – 165] | 1,2 % [0,6 – 1,7] | 5,0 s [5,0 – 5,1] |
| 100 soutenances | Timefold, 10 s | 15 | 100 | 0 | 9 363 [9 337 – 9 549] | 158 [84 – 241] | 1,7 % [0,9 – 2,5] | 10,0 s [10,0 – 10,0] |
| 100 soutenances | Timefold, 25 s | 15 | 100 | 0 | 9 313 [9 256 – 9 453] | 240 [139 – 327] | 2,5 % [1,5 – 3,4] | 25,0 s [25,0 – 25,1] |
| 100 soutenances | Timefold, production | 15 | 100 | 0 | 9 313 [9 256 – 9 442] | 240 [139 – 327] | 2,5 % [1,5 – 3,4] | 25,0 s [25,0 – 25,0] |
| difficile (50) | Glouton | 1 | 20 | 0 | 770 | — | — | 3 ms |
| difficile (50) | Timefold, 5 s | 3 | 20 | 0 | 737 [729 – 739] | 33 [31 – 41] | 4,3 % [4,0 – 5,3] | 5,0 s [5,0 – 5,0] |
| difficile (50) | Timefold, 10 s | 3 | 20 | 0 | 735 [729 – 737] | 35 [33 – 41] | 4,5 % [4,3 – 5,3] | 10,0 s [10,0 – 10,0] |
| difficile (50) | Timefold, 25 s | 3 | 20 | 0 | 735 [729 – 737] | 35 [33 – 41] | 4,5 % [4,3 – 5,3] | 25,0 s [25,0 – 25,0] |
| difficile (50) | Timefold, production | 3 | 20 | 0 | 735 [729 – 737] | 35 [33 – 41] | 4,5 % [4,3 – 5,3] | 14,6 s [14,0 – 16,1] |

## Détail des pénalités

Valeurs brutes (avant pondération), médianes. « C-07 au-dessus du plancher » : C-07 moins le plancher prouvé dans `PlancherEquilibre`, pour les mêmes soutenances placées.

| Jeux | Algorithme | C-07 | C-07 au-dessus du plancher | C-08 | C-09 | C-10 |
|---|---|---|---|---|---|---|
| 20 soutenances | Glouton | 568 [552 – 594] | 46 [22 – 72] | 12 [5 – 27] | 26 [20 – 27] | 29 [26 – 39] |
| 20 soutenances | Timefold, 5 s | 532 [524 – 542] | 6 [0 – 16] | 5 [0 – 13] | 12 [7 – 19] | 17 [9 – 24] |
| 20 soutenances | Timefold, 10 s | 534 [526 – 540] | 8 [4 – 18] | 1 [−7 – 11] | 10 [7 – 13] | 13 [9 – 23] |
| 20 soutenances | Timefold, 25 s | 530 [522 – 540] | 6 [0 – 16] | 0 [−9 – 2] | 6 [2 – 11] | 10 [6 – 14] |
| 20 soutenances | Timefold, production | 530 [522 – 542] | 6 [0 – 16] | −1 [−9 – 2] | 6 [2 – 10] | 10 [6 – 19] |
| 50 soutenances | Glouton | 2 550 [2 490 – 2 724] | 80 [42 – 254] | 17 [10 – 27] | 64 [59 – 69] | 72 [66 – 87] |
| 50 soutenances | Timefold, 5 s | 2 470 [2 452 – 2 488] | 10 [4 – 36] | 52 [37 – 75] | 41 [33 – 45] | 71 [57 – 81] |
| 50 soutenances | Timefold, 10 s | 2 468 [2 456 – 2 486] | 12 [6 – 22] | 42 [28 – 49] | 34 [27 – 42] | 73 [58 – 81] |
| 50 soutenances | Timefold, 25 s | 2 464 [2 454 – 2 488] | 8 [2 – 18] | 27 [16 – 38] | 27 [22 – 33] | 65 [50 – 78] |
| 50 soutenances | Timefold, production | 2 462 [2 454 – 2 478] | 6 [2 – 14] | 29 [16 – 37] | 27 [23 – 31] | 66 [50 – 78] |
| 100 soutenances | Glouton | 8 836 [8 752 – 8 972] | 146 [68 – 282] | 24 [1 – 56] | 126 [120 – 134] | 134 [128 – 149] |
| 100 soutenances | Timefold, 5 s | 8 758 [8 696 – 8 858] | 74 [6 – 168] | 70 [45 – 101] | 91 [84 – 106] | 183 [170 – 194] |
| 100 soutenances | Timefold, 10 s | 8 750 [8 698 – 8 838] | 66 [16 – 148] | 66 [49 – 93] | 86 [80 – 102] | 178 [157 – 197] |
| 100 soutenances | Timefold, 25 s | 8 744 [8 692 – 8 826] | 58 [8 – 136] | 55 [35 – 79] | 79 [68 – 85] | 169 [147 – 185] |
| 100 soutenances | Timefold, production | 8 744 [8 692 – 8 826] | 58 [8 – 136] | 58 [35 – 79] | 79 [68 – 83] | 168 [147 – 178] |
| difficile (50) | Glouton | 650 | 120 | 3 | 27 | 6 |
| difficile (50) | Timefold, 5 s | 650 | 120 | 3 | 18 [16 – 18] | 9 [9 – 11] |
| difficile (50) | Timefold, 10 s | 650 | 120 | 3 | 18 [16 – 18] | 9 [7 – 9] |
| difficile (50) | Timefold, 25 s | 650 | 120 | 3 | 18 [16 – 18] | 9 [7 – 9] |
| difficile (50) | Timefold, production | 650 | 120 | 3 | 18 [16 – 18] | 9 [7 – 9] |

## Jeu par jeu, Timefold 25 s

Gain en % pour chaque jeu : médiane [min – max] des 3 graines. Les 15 exécutions d'une taille ne sont pas indépendantes : elles viennent de 5 jeux.

| Jeux | Jeu 1 | Jeu 2 | Jeu 3 | Jeu 4 | Jeu 5 |
|---|---|---|---|---|---|
| 20 soutenances | 22,1 % [21,9 – 22,2] | 26,1 % [25,8 – 26,1] | 25,2 % [25,2 – 25,5] | 21,3 % [21,0 – 21,3] | 19,4 % [19,3 – 19,4] |
| 50 soutenances | 12,6 % [12,4 – 12,7] | 8,7 % [8,5 – 8,8] | 6,7 % [6,6 – 6,8] | 7,2 % [6,8 – 7,3] | 6,4 % [6,4 – 6,5] |
| 100 soutenances | 2,7 % [2,7 – 2,8] | 3,3 % [3,1 – 3,4] | 2,5 % [2,5 – 2,6] | 1,5 % [1,5 – 1,5] | 1,8 % [1,8 – 1,9] |
| difficile (50) | 4,5 % [4,3 – 5,3] | — | — | — | — |
