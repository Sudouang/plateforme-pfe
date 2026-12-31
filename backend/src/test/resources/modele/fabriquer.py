"""Fabrique le petit modèle ONNX des tests (US-56) : un tableau de 6 vecteurs, un par mot.

La CI vérifie ainsi toute la chaîne (découpage, modèle, moyenne) sans télécharger de vrai modèle.
Lancer : python3 fabriquer.py
"""
import struct


def entier(n):
    octets = b""
    while n > 127:
        octets += bytes([n & 127 | 128])
        n >>= 7
    return octets + bytes([n])


def champ(numero, valeur):
    if isinstance(valeur, int):
        return entier(numero << 3) + entier(valeur)
    if isinstance(valeur, str):
        valeur = valeur.encode()
    return entier(numero << 3 | 2) + entier(len(valeur)) + valeur


def variable(nom, type_, dims):
    forme = b"".join(champ(1, champ(1, d) if isinstance(d, int) else champ(2, d)) for d in dims)
    return champ(1, nom) + champ(2, champ(1, champ(1, type_) + champ(2, forme)))


FLOAT, INT64 = 1, 7
# [CLS], [SEP], inconnu, chat, chien, réseau : « chat » et « chien » sont proches.
VECTEURS = [(0, 0, 0), (0, 0, 0), (0, 0, 1), (4, 3, 0), (3, 4, 0), (0, 0, 5)]
tableau = (champ(1, 6) + champ(1, 3) + champ(2, FLOAT) + champ(8, "vecteurs")
           + champ(9, b"".join(struct.pack("<3f", *v) for v in VECTEURS)))
noeud = champ(1, "vecteurs") + champ(1, "input_ids") + champ(2, "last_hidden_state") + champ(4, "Gather")
graphe = (champ(1, noeud) + champ(2, "essai") + champ(5, tableau)
          + champ(11, variable("input_ids", INT64, ["lot", "mots"]))
          + champ(11, variable("attention_mask", INT64, ["lot", "mots"]))
          + champ(12, variable("last_hidden_state", FLOAT, ["lot", "mots", 3])))
with open("model.onnx", "wb") as f:
    f.write(champ(1, 8) + champ(7, graphe) + champ(8, champ(1, "") + champ(2, 13)))
