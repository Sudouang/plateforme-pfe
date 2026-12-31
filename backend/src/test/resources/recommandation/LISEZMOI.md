# Essai des modèles de langue et évaluation des recommandations (US-56)

Les modèles sont déjà entraînés par leurs auteurs. Ils sont utilisés tels quels, sans être entraînés ici.

| Nom | Modèle | Auteur | Licence | Version | Fichier |
|---|---|---|---|---|---|
| `e5-small` | multilingual-e5-small | intfloat (L. Wang et al., arXiv 2402.05672) | MIT | 614241f622 | complet, 470 Mo |
| `e5-small-reduit` | le même | le même | MIT | 614241f622 | réduit, 118 Mo |
| `minilm-reduit` | paraphrase-multilingual-MiniLM-L12-v2 | Sentence Transformers | Apache 2.0 | e8f8c21122 | réduit, 118 Mo |

Versions complètes, tailles et empreintes SHA-256 : `infra/modeles/modeles.txt`.

## Règles, écrites avant tout calcul de score

### Lecture des textes

1. Un vecteur est la moyenne des vecteurs des morceaux de mots, ramenée à une longueur de 1. Le score est le
   cosinus de deux vecteurs.
2. E5 lit au plus 512 morceaux de mots, MiniLM 128 (valeurs de leurs auteurs).
3. E5 demande un préfixe. Paires de l'US-57 : « query: » des deux côtés, car sa documentation le demande pour
   comparer deux textes de même nature. Recommandations : « query: » pour les compétences, « passage: » pour les
   sujets. MiniLM n'a pas de préfixe.
4. Texte d'une paire : titre, description et objectifs, comme pour les mots pondérés.
5. Texte d'un sujet à recommander : les mêmes, plus « Technologies : … ». Les mots pondérés lisent aussi cette
   ligne, à la fin des objectifs, pour que la comparaison soit juste.

### Paires de l'US-57 (doublons)

1. Mêmes moitiés et même règle que l'US-57 : meilleur F1 sur la première moitié, le seuil le plus bas à égalité.
2. Les seuils des modèles vont de 0,1 % à 99,9 %, de 0,1 en 0,1, car les scores d'E5 sont serrés entre 0,7 et 1.
   Les mots pondérés gardent leur seuil de 9 % et leur résultat déjà mesuré.
3. Les trois seuils sont enregistrés dans un commit avant de mesurer la seconde moitié, une seule fois par modèle.
4. Ces résultats ne servent pas à choisir le modèle, et l'alerte de l'US-57 ne change pas.
5. Les erreurs des mots pondérés sur la seconde moitié sont déjà connues : cette moitié n'est plus tout à fait
   neuve. Aucun réglage des modèles ne s'appuie sur elle.

### Recommandations

1. 10 profils fictifs, 15 sujets de leur filière chacun. L'étudiant répond « convient » ou « ne convient pas » aux
   150 lignes, sans score. Il relit une fois ses réponses, puis elles sont définitives.
2. 5 profils servent aux réglages, 5 à la vérification. Chaque moitié contient une fois chacune des cinq sortes de
   profil : une seule compétence, compétences vagues, mots différents de ceux des sujets, fautes de frappe,
   compétences précises. Le tirage est dans une clé gardée hors du dépôt ; son empreinte est plus bas.
3. Mesure : parmi les 5 sujets les mieux classés d'un profil, combien conviennent. On additionne les 5 profils d'une
   moitié : 25 au plus. Un profil avec moins de 5 sujets qui conviennent ne peut pas atteindre 5 ; le maximum
   possible est donc toujours donné à côté.
4. Sujets de même score : on compte la moyenne de tous les ordres possibles. Un classement ne gagne donc rien par
   hasard, et le total peut avoir une décimale.
5. Deux façons de lire les compétences sont essayées sur les profils de réglage, pour chaque modèle et pour les mots
   pondérés : A, toutes ensemble dans un seul texte ; B, une par une, le score du sujet étant la moyenne. À total
   égal, B est gardée, car elle dit quelle compétence a compté.
6. Comparaisons simples : l'ordre au hasard (valeur moyenne exacte) et le nombre de compétences écrites telles
   quelles dans les technologies du sujet, sans tenir compte des accents ni des majuscules.

### Choix du modèle

1. Un modèle est écarté si la mémoire totale du backend augmente de plus de 600 Mo, ou si la lecture d'un sujet
   prend plus d'une seconde (médiane). Si les trois sont écartés, l'essai s'arrête.
2. Parmi les autres : le meilleur total sur les 5 profils de réglage. Deux totaux qui diffèrent de 1 au plus sont à
   égalité ; on prend alors celui qui utilise le moins de mémoire, puis le plus rapide.
3. Le modèle choisi, sa façon de lire et ceux des mots pondérés sont enregistrés dans un commit avant de mesurer,
   une seule fois, les 5 profils de vérification.

### Ce que veut dire « à égalité » avec les mots pondérés

Sur les 5 profils de vérification, on compare les deux totaux (25 au plus) :

- **à égalité** : l'écart est de 1 au plus, dans un sens ou dans l'autre. Un sujet sur 25, c'est une seule réponse
  de l'étudiant qui change : un tel écart ne prouve rien ;
- **meilleure** : l'IA a plus de 1 de plus ;
- **moins bonne** : l'IA a plus de 1 de moins.

À égalité ou meilleure, l'IA est gardée. Moins bonne, le travail s'arrête et l'étudiant décide avec les chiffres.
Avec 5 profils, même un écart de 2 ou 3 reste une indication, pas une preuve.

### Fichiers

- `sujets.csv` : 60 sujets fictifs, 15 par filière ; `profils.csv` : 10 profils ; `lignes.csv` : les 150 lignes, en
  ordre mélangé. Une partie des textes vient des sujets de l'US-57.
- Un sujet « convient » si au moins une des compétences déclarées aide vraiment à le réaliser.
- La clé (moitié et sorte de chaque profil) reste hors du dépôt jusqu'à la fin du classement. Empreinte SHA-256 :

      2d7f2881a8f98311bd3feb61aa0dc59e28794ee7182e83d5283990851a3aa87c

### Second avis (facultatif)

Une deuxième personne classe 30 des 150 lignes, 3 par profil, sans voir les réponses de l'étudiant. On donne la part
de réponses identiques et le kappa de Cohen, qui retire les accords dus au hasard. Ses réponses ne changent pas le
classement.

## Résultats sur les paires de l'US-57

Première moitié (choix du seuil), mesurée avant d'ouvrir la seconde :

| Calcul | Seuil | Trouvés | Manqués | Fausses alertes | Bien laissées | F1 |
|---|---|---|---|---|---|---|
| Mots pondérés (US-57) | 9 % | 10 | 6 | 3 | 21 | 0,690 |
| `e5-small` | 89,3 % | 15 | 1 | 4 | 20 | 0,857 |
| `e5-small-reduit` | 88,8 % | 16 | 0 | 6 | 18 | 0,842 |
| `minilm-reduit` | 53,4 % | 16 | 0 | 1 | 23 | 0,970 |

Seconde moitié, mesurée une seule fois, le 31 décembre 2026, après l'enregistrement des seuils (commit 3206f88) :

| Calcul | Trouvés | Manqués | Fausses alertes | Bien laissées | Précision | Rappel | F1 |
|---|---|---|---|---|---|---|---|
| Mots pondérés (US-57) | 10 | 7 | 3 | 20 | 76,9 % | 58,8 % | 0,667 |
| `e5-small` | 15 | 2 | 3 | 20 | 83,3 % | 88,2 % | 0,857 |
| `e5-small-reduit` | 15 | 2 | 4 | 19 | 78,9 % | 88,2 % | 0,833 |
| `minilm-reduit` | 15 | 2 | 3 | 20 | 83,3 % | 88,2 % | 0,857 |

Les trois modèles manquent les mêmes paires : 58 (VoIP et Asterisk) et 23, l'erreur de saisie confirmée dans l'US-57.
Tous signalent à tort 6 (paie et congés) et 13 (suivi et réservation d'autocars). Ces résultats portent sur les doublons :
ils ne disent rien des conseils aux étudiants et ne servent pas à choisir le modèle.

## Mémoire et temps

Mesurés sur l'ordinateur de l'étudiant (Intel i5-7200U, 4 fils, 7 Go), dans le conteneur Docker. Temps : 3 lectures des 60
sujets. Mémoire : backend complet, après 300 lectures, moyenne de deux démarrages. La mémoire propre est celle du
programme ; le total compte aussi les fichiers gardés en cache, que le système reprend s'il en a besoin.

| Backend | Mémoire propre | Total | Un sujet (médiane) | 200 sujets |
|---|---|---|---|---|
| Image déployée, avant l'US-56 | 458 Mo | 496 Mo | | |
| Nouvelle image, sans modèle | 515 Mo | 520 Mo | | |
| `minilm-reduit` | 906 Mo | 1 063 Mo | 30 ms | 6,1 s |
| `e5-small-reduit` | 1 025 Mo | 1 150 Mo | 29 ms | 5,5 s |
| `e5-small` | 1 308 Mo | 1 501 Mo | 34 ms | 6,7 s |

Aucun sujet n'est coupé : le plus long fait 102 morceaux de mots.

## Sans Internet

Le modèle et le découpage du texte marchent dans l'image Docker avec `--network none`, le disque en lecture seule (sauf
`/tmp`) et l'utilisateur normal `pfe`. Rien n'est téléchargé au démarrage.

ONNX Runtime 1.32.0 envoie par défaut des données techniques à Microsoft (`docs/Privacy.md` de son dépôt). L'image
Docker et les tests définissent `ORT_DISABLE_TELEMETRY=1`, qui l'arrête avant son ouverture ; sans cette variable, le
modèle refuse de s'ouvrir.

Trafic vérifié le 31 décembre 2026, avec ce réglage : backend complet dans Docker, sur un réseau qui a accès à Internet,
`minilm-reduit` ouvert, 300 sujets lus. Tous les paquets ont été enregistrés pendant 99 secondes, d'avant le démarrage
jusqu'après l'arrêt. Le conteneur n'a ouvert que 10 connexions, toutes vers sa base PostgreSQL, et n'a cherché qu'un nom
sur le réseau, celui de cette base. Aucun paquet n'est parti vers l'extérieur.

## Modèles écartés par la mémoire

Décidé le 31 décembre 2026, avant tout score sur les profils. La limite est de 600 Mo de mémoire totale en plus, à partir
des 496 Mo de l'image déployée : `e5-small` (+1 005 Mo) et `e5-small-reduit` (+654 Mo) sont écartés. `minilm-reduit`
(+567 Mo) reste seul ; les 5 profils de réglage ne servent plus qu'à choisir la façon de lire les compétences (A ou B).

## Installer un modèle sur une autre machine

- Avec Internet : `infra/modeles/installer.sh <nom>`, une seule fois. Le script télécharge la version figée, reprend après
  une coupure et refuse un fichier dont l'empreinte est fausse.
- Sans Internet : copier le dossier `modeles/<nom>` (clé USB), puis lancer la même commande, qui ne fait que vérifier.
- Le dossier est monté en lecture seule dans le conteneur, et `APP_MODELE_DOSSIER` donne son chemin. Sans modèle,
  l'application démarre normalement.

La CI ne télécharge aucun modèle : elle teste toute la chaîne avec un modèle de 285 octets, fabriqué par
`src/test/resources/modele/fabriquer.py`. `EvaluationModelesTest` se lance à la main.
