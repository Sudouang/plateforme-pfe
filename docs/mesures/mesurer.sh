#!/bin/bash
# US-47 : comparaison mesurée du glouton et de Timefold (voir README.md dans ce dossier).
#
#   docs/mesures/mesurer.sh [CSV] [MAX]
#
# CSV : fichier des mesures (par défaut docs/mesures/comparaison-algorithmes.csv) ; une mesure coupée
# reprend là où elle s'est arrêtée si l'on relance avec le même fichier.
# MAX : au plus ce nombre de mesures dans cette session (0 = toutes), pour un essai court.
#
# La mesure tourne dans une unité systemd de l'utilisateur, limitée en mémoire, sans l'agent JaCoCo
# (qui ralentirait le code mesuré) ; la mise en veille est empêchée pendant la mesure seulement.
# Avant de lancer : ordinateur sur secteur, rien d'autre de lourd (ni build, ni navigateur, ni
# conteneurs backend et frontend).
set -euo pipefail

depot="$(cd "$(dirname "$0")/../.." && pwd)"
sortie="$(realpath -m "${1:-$depot/docs/mesures/comparaison-algorithmes.csv}")"
max="${2:-0}"
journal="${sortie%.csv}.log"
commit="$(git -C "$depot" rev-parse --short HEAD)"

if [ "$(cat /sys/class/power_supply/AC/online 2>/dev/null || echo 1)" != "1" ]; then
    echo "L'ordinateur n'est pas sur secteur : branchez-le avant de mesurer." >&2
    exit 1
fi

echo "Mesure lancée ; journal : $journal"
systemd-run --user --wait --collect --quiet --unit "pfe-mesures47-$(date +%s)" \
    -p MemoryMax=1800M -p WorkingDirectory="$depot/backend" \
    --setenv=JAVA_HOME="${JAVA_HOME:-}" --setenv=PATH="$PATH" \
    /bin/bash -c "exec systemd-inhibit --what=sleep:idle --who='Plateforme PFE' --why='Mesures US-47' \
        ./mvnw -B test -Dtest=ComparaisonAlgorithmesTest -Dcomparaison=true -Djacoco.skip=true \
        -DargLine=-Xmx1g -Dcommit=$commit -Dcomparaison.sortie='$sortie' -Dcomparaison.max=$max \
        > '$journal' 2>&1"
echo "Mesure terminée : $(grep -c '^[0-9]*;mesure;' "$sortie") ligne(s) de mesure dans $sortie"
