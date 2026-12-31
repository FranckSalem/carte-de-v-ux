"""Trouve la poignee blanche au milieu d'un bord dans une capture (pour l'essai automatique)."""
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGB"); w, h = im.size; p = im.load()
or_ = lambda c: c[0] > 235 and 175 < c[1] < 205 and 60 < c[2] < 95
# cadre dore : longues lignes d'or dans la zone de la carte
def nb_col(x): return sum(or_(p[x, y]) for y in range(330, 1420, 2))
def nb_lig(y): return sum(or_(p[x, y]) for x in range(0, w, 2))
cols = [x for x in range(w) if nb_col(x) > 60]; ligs = [y for y in range(330, 1420) if nb_lig(y) > 60]
g, d, ht, b = cols[0], cols[-1], ligs[0], ligs[-1]
print(*{"gauche": (g + 1, (ht + b) // 2), "droite": (d - 1, (ht + b) // 2), "haut": ((g + d) // 2, ht + 1), "bas": ((g + d) // 2, b - 1)}[sys.argv[2]])
