#!/usr/bin/env bash
# US-56 : installe un modèle de langue dans modeles/<nom>, une seule fois. Ensuite, plus besoin d'Internet.
#
#   infra/modeles/installer.sh minilm-reduit
#
# Un fichier déjà présent est vérifié, pas téléchargé. Pour une machine sans Internet, copier le dossier
# modeles/<nom> depuis une autre machine, puis relancer cette commande : elle ne fait alors que vérifier.
set -euo pipefail

ici="$(cd "$(dirname "$0")" && pwd)"
liste="$ici/modeles.txt"
nom="${1:-}"
if [[ -z "$nom" ]] || ! grep -q "^$nom|" "$liste"; then
  echo "Usage : $0 <nom>, avec un nom parmi : $(grep -v '^#' "$liste" | cut -d'|' -f1 | sort -u | xargs)" >&2
  exit 2
fi
dossier="${MODELES_DOSSIER:-$ici/../../modeles}/$nom"
mkdir -p "$dossier"

conforme() { [[ -f "$1" ]] && echo "$2  $1" | sha256sum --check --status 2>/dev/null; }

while IFS='|' read -r _ depot version source local _ empreinte; do
  cible="$dossier/$local"
  if [[ ! -f "$cible" ]]; then
    echo "Téléchargement de $depot, $source (version ${version:0:10})"
    # Une coupure ne fait pas tout recommencer : chaque essai reprend là où le précédent s'est arrêté.
    for essai in 1 2 3 4 5; do
      conforme "$cible.partiel" "$empreinte" && break
      curl --fail --location --silent --show-error --http1.1 --continue-at - --output "$cible.partiel" \
        "https://huggingface.co/$depot/resolve/$version/$source" && break
      echo "Essai $essai interrompu."
      sleep 3
    done
    if ! conforme "$cible.partiel" "$empreinte"; then
      rm -f "$cible.partiel"
      echo "Empreinte incorrecte pour $local : fichier refusé." >&2
      exit 1
    fi
    mv "$cible.partiel" "$cible"
  elif ! conforme "$cible" "$empreinte"; then
    echo "Empreinte incorrecte pour $cible : supprimez ce fichier et relancez." >&2
    exit 1
  fi
  echo "Vérifié : $cible"
done < <(grep "^$nom|" "$liste")
# Le conteneur lit ces fichiers avec un autre utilisateur.
chmod a+rx "$dossier"
chmod a+r "$dossier"/*
