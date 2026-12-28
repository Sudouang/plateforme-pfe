#!/usr/bin/env python3
"""US-47 : tableau et graphiques de la comparaison du glouton et de Timefold.

Tout est calculé à partir du CSV brut écrit par ComparaisonAlgorithmesTest, sans chiffre recopié à
la main ; seule la bibliothèque standard de Python est utilisée. Le script écrit, à côté du CSV :

- tableau.md : les tableaux repris dans le mémoire ;
- graphique-gain.svg : gain de Timefold sur le glouton selon le réglage, par taille ;
- graphique-penalites.svg : variation de chaque pénalité pondérée à 25 s, par taille.

    python3 docs/mesures/graphiques.py [CSV]

Conversion en PNG (ImageMagick) : voir README.md.
"""

import csv
import math
import re
import statistics
import sys
from collections import defaultdict
from pathlib import Path

TAILLES = ["20", "50", "100"]
DIFFICILE = "difficile"
REGLAGES = ["timefold-5s", "timefold-10s", "timefold-25s", "production"]
NOMS_REGLAGES = {
    "glouton": "Glouton",
    "timefold-5s": "Timefold, 5 s",
    "timefold-10s": "Timefold, 10 s",
    "timefold-25s": "Timefold, 25 s",
    "production": "Timefold, production",
}
PENALITES = ["c07", "c08", "c09", "c10"]
NOMS_PENALITES = {"c07": "C-07", "c08": "C-08", "c09": "C-09", "c10": "C-10"}
# Noms courts tirés du cahier des charges (6.3) : « Équilibrer le nombre de jurys », « Réduire les
# trous dans la journée », « … dont la spécialité correspond au domaine », « changements de salle ».
SENS_PENALITES = {"c07": "équilibre des jurys", "c08": "trous", "c09": "spécialité",
                  "c10": "changements de salle"}
ESPACE = "\u00a0"


# --- Lecture ---------------------------------------------------------------------------------


def lire(chemin):
    """Les lignes de mesure (sans la chauffe) et les poids lus dans l'en-tête du CSV."""
    entete, donnees, poids = [], [], None
    with open(chemin, encoding="utf-8") as f:
        for ligne in f:
            if ligne.startswith("#"):
                trouve = re.search(r"poids C-07 à C-10 (\d+) (\d+) (\d+) (\d+)", ligne)
                if trouve:
                    poids = dict(zip(PENALITES, map(int, trouve.groups())))
            else:
                entete.append(ligne)
    if poids is None:
        raise SystemExit("Poids introuvables dans l'en-tête du CSV.")
    for d in csv.DictReader(entete, delimiter=";"):
        if d["phase"] != "mesure":
            continue
        for cle in ("placees", "violations", "total", "plancher_c07", "duree_ms", *PENALITES):
            d[cle] = int(d[cle])
        donnees.append(d)
    return donnees, poids


def glouton_par_jeu(donnees):
    """Pour chaque jeu, le résultat du glouton (le même à chaque répétition) et sa durée médiane."""
    repetitions = defaultdict(list)
    for d in donnees:
        if d["reglage"] == "glouton":
            repetitions[(d["taille"], d["graine_jeu"])].append(d)
    resultats = {}
    for jeu, lignes in repetitions.items():
        premier = lignes[0]
        for autre in lignes[1:]:
            if any(autre[c] != premier[c] for c in ("placees", "violations", "total", *PENALITES)):
                raise SystemExit(f"Le glouton n'a pas donné le même résultat à chaque répétition : {jeu}")
        resultats[jeu] = dict(premier, duree_ms=statistics.median(l["duree_ms"] for l in lignes))
    return resultats


def comparer(donnees, gloutons, poids):
    """Chaque exécution de Timefold, avec son écart au glouton du même jeu."""
    lignes = []
    for d in donnees:
        g = gloutons.get((d["taille"], d["graine_jeu"]))
        if d["reglage"] == "glouton" or g is None:
            continue
        comparable = d["placees"] == g["placees"] and d["violations"] == 0 and g["violations"] == 0
        gain = g["total"] - d["total"] if comparable else None
        lignes.append({
            **d,
            "comparable": comparable,
            "ecart_placees": d["placees"] - g["placees"],
            "gain_points": gain,
            # Pas de pourcentage d'un total nul ou négatif (C-08 peut l'être).
            "gain_pct": 100 * gain / g["total"] if comparable and g["total"] > 0 else None,
            "variations": {c: poids[c] * (d[c] - g[c]) for c in PENALITES},
            "excedent_c07": d["c07"] - d["plancher_c07"],
        })
    return lignes


# --- Statistiques et formats -----------------------------------------------------------------


def etendue(valeurs):
    """Médiane, minimum et maximum, ou None sans valeur."""
    valeurs = [v for v in valeurs if v is not None]
    if not valeurs:
        return None
    return statistics.median(valeurs), min(valeurs), max(valeurs)


def nombre(x, decimales=0):
    """Nombre à la française : espace insécable des milliers, virgule décimale."""
    if x is None:
        return "—"
    texte = f"{x:,.{decimales}f}".replace(",", ESPACE).replace(".", ",")
    return texte.replace("-", "−")


def avec_etendue(e, decimales=0, suffixe=""):
    if e is None:
        return "—"
    med, bas, haut = e
    if bas == haut:
        return f"{nombre(med, decimales)}{suffixe}"
    return f"{nombre(med, decimales)}{suffixe} [{nombre(bas, decimales)} – {nombre(haut, decimales)}]"


def secondes(e):
    """Une durée en millisecondes, écrite en ms sous la seconde, sinon en s."""
    if e is None:
        return "—"
    if e[2] < 1000:
        return avec_etendue(e, 0, f"{ESPACE}ms")
    return avec_etendue(tuple(v / 1000 for v in e), 1, f"{ESPACE}s")


# --- Tableaux --------------------------------------------------------------------------------


def tableaux(gloutons, comparaisons, poids):
    par_reglage = defaultdict(list)
    for c in comparaisons:
        par_reglage[(c["taille"], c["reglage"])].append(c)
    md = []
    md.append("# Comparaison du glouton et de Timefold (US-47)\n")
    md.append("Généré par `graphiques.py` à partir de `comparaison-algorithmes.csv` ; ne pas modifier à la main. "
              "Médiane [minimum – maximum] des exécutions de chaque ligne : pour une taille du critère, 5 jeux "
              "pour le glouton, 5 jeux × 3 graines pour Timefold ; pour le jeu difficile, 1 jeu et 3 graines. "
              f"Poids C-07 à C-10 : {' '.join(str(poids[c]) for c in PENALITES)} (H-20).\n")

    md.append("## Qualité et durée\n")
    md.append("| Jeux | Algorithme | Exécutions | Placées | Violations | Pénalité totale | Gain en points "
              "| Gain en % | Durée |")
    md.append("|---|---|---|---|---|---|---|---|---|")
    for taille in [*TAILLES, DIFFICILE]:
        jeux = [g for (t, _), g in sorted(gloutons.items()) if t == taille]
        if not jeux:
            continue
        nom = f"{taille} soutenances" if taille != DIFFICILE else "difficile (50)"
        md.append(f"| {nom} | Glouton | {len(jeux)} | {avec_etendue(etendue(g['placees'] for g in jeux))} "
                  f"| {max(g['violations'] for g in jeux)} | {avec_etendue(etendue(g['total'] for g in jeux))} "
                  f"| — | — | {secondes(etendue(g['duree_ms'] for g in jeux))} |")
        for reglage in REGLAGES:
            lignes = par_reglage.get((taille, reglage), [])
            if not lignes:
                continue
            non_comparables = sum(1 for l in lignes if not l["comparable"])
            note = f" ({non_comparables} non comparable(s))" if non_comparables else ""
            md.append(f"| {nom} | {NOMS_REGLAGES[reglage]} | {len(lignes)}{note} "
                      f"| {avec_etendue(etendue(l['placees'] for l in lignes))} "
                      f"| {max(l['violations'] for l in lignes)} "
                      f"| {avec_etendue(etendue(l['total'] for l in lignes))} "
                      f"| {avec_etendue(etendue(l['gain_points'] for l in lignes))} "
                      f"| {avec_etendue(etendue(l['gain_pct'] for l in lignes), 1, ESPACE + '%')} "
                      f"| {secondes(etendue(l['duree_ms'] for l in lignes))} |")
    md.append("")

    md.append("## Détail des pénalités\n")
    md.append("Valeurs brutes (avant pondération), médianes. « C-07 au-dessus du plancher » : C-07 moins le "
              "plancher prouvé dans `PlancherEquilibre`, pour les mêmes soutenances placées.\n")
    md.append("| Jeux | Algorithme | C-07 | C-07 au-dessus du plancher | C-08 | C-09 | C-10 |")
    md.append("|---|---|---|---|---|---|---|")
    for taille in [*TAILLES, DIFFICILE]:
        jeux = [g for (t, _), g in sorted(gloutons.items()) if t == taille]
        if not jeux:
            continue
        nom = f"{taille} soutenances" if taille != DIFFICILE else "difficile (50)"
        cellules = [avec_etendue(etendue(g["c07"] for g in jeux)),
                    avec_etendue(etendue(g["c07"] - g["plancher_c07"] for g in jeux))]
        cellules += [avec_etendue(etendue(g[c] for g in jeux)) for c in PENALITES[1:]]
        md.append(f"| {nom} | Glouton | {' | '.join(cellules)} |")
        for reglage in REGLAGES:
            lignes = par_reglage.get((taille, reglage), [])
            if not lignes:
                continue
            cellules = [avec_etendue(etendue(l["c07"] for l in lignes)),
                        avec_etendue(etendue(l["excedent_c07"] for l in lignes))]
            cellules += [avec_etendue(etendue(l[c] for l in lignes)) for c in PENALITES[1:]]
            md.append(f"| {nom} | {NOMS_REGLAGES[reglage]} | {' | '.join(cellules)} |")
    md.append("")

    md.append("## Jeu par jeu, Timefold 25 s\n")
    md.append("Gain en % pour chaque jeu : médiane [min – max] des 3 graines. Les 15 exécutions d'une taille "
              "ne sont pas indépendantes : elles viennent de 5 jeux.\n")
    md.append("| Jeux | " + " | ".join(f"Jeu {i}" for i in range(1, 6)) + " |")
    md.append("|---|" + "---|" * 5)
    for taille in [*TAILLES, DIFFICILE]:
        par_jeu = defaultdict(list)
        for l in par_reglage.get((taille, "timefold-25s"), []):
            par_jeu[int(l["jeu"])].append(l["gain_pct"])
        if not par_jeu:
            continue
        nom = f"{taille} soutenances" if taille != DIFFICILE else "difficile (50)"
        cellules = [avec_etendue(etendue(par_jeu.get(i, [])), 1, ESPACE + "%") for i in range(1, 6)]
        md.append(f"| {nom} | {' | '.join(cellules)} |")
    md.append("")
    return "\n".join(md), par_reglage


# --- Graphiques SVG (noir et blanc) ----------------------------------------------------------


def graduations(bas, haut, nombre_voulu=6):
    """Des graduations rondes (1, 2, 2,5 ou 5 × 10^n) qui couvrent [bas, haut]."""
    if haut <= bas:
        haut = bas + 1
    brut = (haut - bas) / nombre_voulu
    puissance = 10 ** math.floor(math.log10(brut))
    pas = next(m * puissance for m in (1, 2, 2.5, 5, 10) if m * puissance >= brut)
    ticks = [pas * math.floor(bas / pas)]
    while ticks[-1] < haut - pas * 1e-9:
        ticks.append(round(ticks[-1] + pas, 10))
    return ticks


LARGEUR = 720  # px ; imprimé sur 16 cm, 12 px font environ 7,6 pt
TITRE, SOUS_TITRE, NORMAL, PETIT = 18, 13, 14, 12


def texte(x, y, contenu, taille=NORMAL, ancre="middle", gras=False, rotation=None):
    attributs = f' transform="rotate({rotation} {x} {y})"' if rotation is not None else ""
    poids = ' font-weight="bold"' if gras else ""
    return (f'<text x="{x:.1f}" y="{y:.1f}" font-size="{taille}" text-anchor="{ancre}"{poids}{attributs}>'
            f"{contenu}</text>")


SERIES = {  # forme, remplissage et trait de chaque taille, lisibles en noir et blanc
    "20": ("rond", "black", ""),
    "50": ("carre", "white", "6 4"),
    "100": ("triangle", "#808080", "2 3"),
}


def etiquette(x, y, contenu, taille=PETIT):
    """Un texte centré sur un fond blanc, pour que la grille ne le barre pas."""
    largeur = 0.62 * taille * len(contenu) + 6
    return (f'<rect x="{x - largeur / 2:.1f}" y="{y - taille:.1f}" width="{largeur:.1f}" '
            f'height="{taille + 4:.1f}" fill="white"/>' + texte(x, y, contenu, taille))


def tirets_svg(tirets):
    """L'attribut des tirets d'un trait, absent pour un trait plein."""
    return f' stroke-dasharray="{tirets}"' if tirets else ""


def marque(forme, x, y, remplissage):
    if forme == "rond":
        return f'<circle cx="{x:.1f}" cy="{y:.1f}" r="6" fill="{remplissage}" stroke="black" stroke-width="1.5"/>'
    if forme == "carre":
        return (f'<rect x="{x - 5.5:.1f}" y="{y - 5.5:.1f}" width="11" height="11" fill="{remplissage}" '
                f'stroke="black" stroke-width="1.5"/>')
    return (f'<polygon points="{x:.1f},{y - 7:.1f} {x - 7:.1f},{y + 5.5:.1f} {x + 7:.1f},{y + 5.5:.1f}" '
            f'fill="{remplissage}" stroke="black" stroke-width="1.5"/>')


def graphique_gain(par_reglage, chemin):
    largeur, hauteur = LARGEUR, 600
    gauche, droite, haut, bas = 80, 20, 92, 150
    series = {t: [etendue(l["gain_pct"] for l in par_reglage.get((t, r), [])) for r in REGLAGES] for t in TAILLES}
    valeurs = [v for e in series.values() for p in e if p for v in p]
    if not valeurs:
        return False
    ticks = graduations(min(0, min(valeurs)), max(valeurs) * 1.05)
    y0, y1 = ticks[0], ticks[-1]
    largeur_utile = largeur - gauche - droite
    def y(v):
        return haut + (y1 - v) / (y1 - y0) * (hauteur - haut - bas)
    def x(i, decalage=0):
        return gauche + (i + 0.5) * largeur_utile / len(REGLAGES) + decalage

    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{largeur}" height="{hauteur}" '
           f'viewBox="0 0 {largeur} {hauteur}" font-family="DejaVu Sans, Arial, sans-serif">',
           f'<rect width="{largeur}" height="{hauteur}" fill="white"/>',
           texte(20, 28, "Gain de Timefold sur le glouton (pénalité totale)", TITRE, "start", True),
           texte(20, 50, "Médiane et étendue (minimum – maximum) de 15 exécutions par taille :",
                 SOUS_TITRE, "start"),
           texte(20, 68, "5 jeux fictifs × 3 graines", SOUS_TITRE, "start")]
    for t in ticks:
        svg.append(f'<line x1="{gauche}" x2="{largeur - droite}" y1="{y(t):.1f}" y2="{y(t):.1f}" '
                   f'stroke="{"black" if t == 0 else "#d0d0d0"}" stroke-width="1"/>')
        svg.append(texte(gauche - 8, y(t) + 5, nombre(t, 1 if t != int(t) else 0) + ESPACE + "%", SOUS_TITRE,
                         "end"))
    for i, r in enumerate(REGLAGES):
        etiquette = NOMS_REGLAGES[r].replace("Timefold, ", "")
        svg.append(texte(x(i), hauteur - bas + 24, etiquette))
    svg.append(texte(x(3), hauteur - bas + 44, "25 s glouton compris,", PETIT))
    svg.append(texte(x(3), hauteur - bas + 60, "arrêt à 10 s sans", PETIT))
    svg.append(texte(x(3), hauteur - bas + 76, "amélioration", PETIT))
    svg.append(texte(x(1), hauteur - bas + 44, "limite du solveur seul", PETIT))
    svg.append(texte(22, (haut + hauteur - bas) / 2, "Gain en % de la pénalité du glouton",
                     rotation=-90))
    decalages = {"20": -16, "50": 0, "100": 16}
    for taille, points in series.items():
        forme, remplissage, tirets = SERIES[taille]
        coords = [(x(i, decalages[taille]), y(p[0])) for i, p in enumerate(points[:3]) if p]
        if len(coords) > 1:
            chemin_ligne = " ".join(f"{a:.1f},{b:.1f}" for a, b in coords)
            svg.append(f'<polyline points="{chemin_ligne}" fill="none" stroke="black" stroke-width="1.5" '
                       f'{tirets_svg(tirets)}/>')
        for i, p in enumerate(points):
            if not p:
                continue
            med, mini, maxi = p
            cx = x(i, decalages[taille])
            svg.append(f'<line x1="{cx:.1f}" x2="{cx:.1f}" y1="{y(mini):.1f}" y2="{y(maxi):.1f}" '
                       f'stroke="black" stroke-width="1.2"/>')
            for extremite in (mini, maxi):
                svg.append(f'<line x1="{cx - 5:.1f}" x2="{cx + 5:.1f}" y1="{y(extremite):.1f}" '
                           f'y2="{y(extremite):.1f}" stroke="black" stroke-width="1.2"/>')
            svg.append(marque(forme, cx, y(med), remplissage))
    ly = hauteur - 30  # légende sous le graphique, sur une ligne
    svg.append(texte(20, ly + 5, "Taille :", NORMAL, "start", True))
    for k, taille in enumerate(TAILLES):
        forme, remplissage, tirets = SERIES[taille]
        lx = 100 + k * 205
        svg.append(f'<line x1="{lx}" x2="{lx + 36}" y1="{ly}" y2="{ly}" stroke="black" stroke-width="1.5" '
                   f'{tirets_svg(tirets)}/>')
        svg.append(marque(forme, lx + 18, ly, remplissage))
        svg.append(texte(lx + 46, ly + 5, f"{taille} soutenances", NORMAL, "start"))
    svg.append("</svg>")
    Path(chemin).write_text("\n".join(svg) + "\n", encoding="utf-8")
    return True


MOTIFS = {  # remplissage de chaque pénalité, lisible en noir et blanc
    "c07": "black",
    "c08": "url(#hachures)",
    "c09": "#a0a0a0",
    "c10": "url(#points)",
}


def graphique_penalites(par_reglage, poids, chemin):
    largeur, hauteur = LARGEUR, 656
    gauche, droite, haut, bas = 80, 20, 92, 146
    medianes = {t: {c: etendue(l["variations"][c] for l in par_reglage.get((t, "timefold-25s"), []))
                    for c in PENALITES} for t in TAILLES}
    valeurs = [e[0] for d in medianes.values() for e in d.values() if e]
    if not valeurs:
        return False
    marge = 0.1 * (max(0, max(valeurs)) - min(0, min(valeurs)))
    ticks = graduations(min(0, min(valeurs)) - (marge if min(valeurs) < 0 else 0),
                        max(0, max(valeurs)) + (marge if max(valeurs) > 0 else 0))
    y0, y1 = ticks[0], ticks[-1]
    largeur_utile = largeur - gauche - droite
    def y(v):
        return haut + (y1 - v) / (y1 - y0) * (hauteur - haut - bas)
    groupe = largeur_utile / len(TAILLES)
    barre = groupe / (len(PENALITES) + 1.5)

    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{largeur}" height="{hauteur}" '
           f'viewBox="0 0 {largeur} {hauteur}" font-family="DejaVu Sans, Arial, sans-serif">',
           '<defs><pattern id="hachures" width="7" height="7" patternUnits="userSpaceOnUse" '
           'patternTransform="rotate(45)"><rect width="7" height="7" fill="white"/>'
           '<line x1="0" y1="0" x2="0" y2="7" stroke="black" stroke-width="2.2"/></pattern>'
           '<pattern id="points" width="6" height="6" patternUnits="userSpaceOnUse">'
           '<rect width="6" height="6" fill="white"/><circle cx="3" cy="3" r="1.3" fill="black"/></pattern></defs>',
           f'<rect width="{largeur}" height="{hauteur}" fill="white"/>',
           texte(20, 28, "Ce que Timefold change à chaque pénalité (25 s)", TITRE, "start", True),
           texte(20, 50, "Variation pondérée médiane, Timefold moins glouton, sur 15 exécutions ;",
                 SOUS_TITRE, "start"),
           texte(20, 68, "sous zéro, Timefold fait mieux", SOUS_TITRE, "start")]
    for t in ticks:
        svg.append(f'<line x1="{gauche}" x2="{largeur - droite}" y1="{y(t):.1f}" y2="{y(t):.1f}" '
                   f'stroke="{"black" if t == 0 else "#d0d0d0"}" stroke-width="1"/>')
        svg.append(texte(gauche - 8, y(t) + 5, nombre(t), SOUS_TITRE, "end"))
    svg.append(texte(22, (haut + hauteur - bas) / 2, "Variation en points pondérés", rotation=-90))
    for g, taille in enumerate(TAILLES):
        debut = gauche + g * groupe + barre * 0.75
        for k, c in enumerate(PENALITES):
            e = medianes[taille][c]
            if not e:
                continue
            v = e[0]
            bx = debut + k * barre
            haut_barre, bas_barre = (y(v), y(0)) if v >= 0 else (y(0), y(v))
            svg.append(f'<rect x="{bx + 2:.1f}" y="{haut_barre:.1f}" width="{barre - 4:.1f}" '
                       f'height="{max(bas_barre - haut_barre, 1):.1f}" fill="{MOTIFS[c]}" stroke="black" '
                       f'stroke-width="1.2"/>')
            ty = haut_barre - 6 if v >= 0 else bas_barre + 16
            svg.append(etiquette(bx + barre / 2, ty, nombre(v)))
        svg.append(texte(gauche + (g + 0.5) * groupe, hauteur - bas + 28, f"{taille} soutenances"))
    haut_legende = hauteur - bas + 54  # légende sous le graphique, sur deux colonnes
    svg.append(texte(20, haut_legende + 13, "Pénalité (poids) :", NORMAL, "start", True))
    for k, c in enumerate(PENALITES):
        lx, ly = 20 + (k % 2) * 340, haut_legende + 26 + (k // 2) * 28
        svg.append(f'<rect x="{lx}" y="{ly}" width="22" height="16" fill="{MOTIFS[c]}" stroke="black" '
                   f'stroke-width="1.2"/>')
        svg.append(texte(lx + 30, ly + 13, f"{NOMS_PENALITES[c]} {SENS_PENALITES[c]} (× {poids[c]})", NORMAL,
                         "start"))
    svg.append("</svg>")
    Path(chemin).write_text("\n".join(svg) + "\n", encoding="utf-8")
    return True


def main():
    chemin = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).with_name("comparaison-algorithmes.csv"))
    donnees, poids = lire(chemin)
    gloutons = glouton_par_jeu(donnees)
    comparaisons = comparer(donnees, gloutons, poids)
    md, par_reglage = tableaux(gloutons, comparaisons, poids)
    dossier = chemin.parent
    (dossier / "tableau.md").write_text(md, encoding="utf-8")
    ecrits = ["tableau.md"]
    if graphique_gain(par_reglage, dossier / "graphique-gain.svg"):
        ecrits.append("graphique-gain.svg")
    if graphique_penalites(par_reglage, poids, dossier / "graphique-penalites.svg"):
        ecrits.append("graphique-penalites.svg")
    print(f"{len(donnees)} lignes de mesure lues ; écrit dans {dossier} : {', '.join(ecrits)}")


if __name__ == "__main__":
    main()
