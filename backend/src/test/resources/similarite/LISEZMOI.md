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
