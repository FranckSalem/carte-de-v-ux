package cd.merom.wish

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Déplace le centre selon les axes de l'élément, même s'il est tourné. */
private fun Calque.glisser(dx: Float, dy: Float): Calque {
    val a = rot * PI.toFloat() / 180
    return copy(x = x + dx * cos(a) - dy * sin(a), y = y + dx * sin(a) + dy * cos(a))
}

/** Fait coïncider le cadre d'une image avec ce qu'on en voit, pour que ses bords soient de vrais bords. */
fun Calque.ajusterCadre(): Calque {
    if (type != "image" || cadre) return this
    val (bw, bh) = Rendu.dimensions(fichier) ?: return this
    if (remplir) {
        val e = max(w / bw, h / bh)
        val cx = ((1 - w / (bw * e)) / 2).coerceAtLeast(0f); val cy = ((1 - h / (bh * e)) / 2).coerceAtLeast(0f)
        return copy(cadre = true, rg = cx, rd = cx, rh = cy, rb = cy)
    }
    val e = min(w / bw, h / bh); val lh = bh * e
    val bas = if (role == "photo") (h - lh) / 2 else 0f
    return copy(cadre = true, w = bw * e, h = lh, rg = 0f, rd = 0f, rh = 0f, rb = 0f).glisser(0f, bas)
}

/**
 * Déplace un seul bord de d (positif = vers l'extérieur) ; le bord opposé ne bouge pas.
 * Une image est rognée sans être déformée ; quand il n'y a plus rien à montrer de ce côté, elle s'agrandit.
 */
fun Calque.bord(cote: String, d: Float): Calque {
    val c = ajusterCadre()
    val horiz = cote == "gauche" || cote == "droite"
    val sens = if (cote == "gauche" || cote == "haut") -1 else 1
    val mini = if (c.type == "texte") 60f else if (c.type == "decor") 3f else 24f
    val avant = if (horiz) c.w else c.h
    val apres = (avant + d).coerceIn(min(mini, avant), 3000f)
    val dep = (apres - avant) / 2 * sens
    var n = if (horiz) c.copy(w = apres).glisser(dep, 0f) else c.copy(h = apres).glisser(0f, dep)
    if (c.type != "image" || !c.cadre || c.etirer) return n
    val vuL = 1 - c.rg - c.rd; val vuH = 1 - c.rh - c.rb
    if (horiz) {
        val v = vuL * apres / avant
        n = when {
            cote == "gauche" && v <= 1 - c.rd -> n.copy(rg = 1 - c.rd - v)
            cote == "droite" && v <= 1 - c.rg -> n.copy(rd = 1 - c.rg - v)
            v <= 1 -> if (cote == "gauche") n.copy(rg = 0f, rd = 1 - v) else n.copy(rd = 0f, rg = 1 - v)
            else -> { val m = (vuH - vuH / v) / 2; n.copy(rg = 0f, rd = 0f, rh = c.rh + m, rb = c.rb + m) }
        }
    } else {
        val v = vuH * apres / avant
        n = when {
            cote == "haut" && v <= 1 - c.rb -> n.copy(rh = 1 - c.rb - v)
            cote == "bas" && v <= 1 - c.rh -> n.copy(rb = 1 - c.rh - v)
            v <= 1 -> if (cote == "haut") n.copy(rh = 0f, rb = 1 - v) else n.copy(rb = 0f, rh = 1 - v)
            else -> { val m = (vuL - vuL / v) / 2; n.copy(rh = 0f, rb = 0f, rg = c.rg + m, rd = c.rd + m) }
        }
    }
    return n
}

/** Agrandit depuis un coin ; le coin opposé reste en place. sx et sy valent -1 ou 1. haut = hauteur affichée. */
fun Calque.coin(sx: Int, sy: Int, dx: Float, dy: Float, haut: Float): Calque {
    val c = ajusterCadre()
    val hh = if (c.type == "image" && c.cadre) c.h else haut
    val f = max(.05f, 1 + (dx * sx / c.w + dy * sy / max(1f, hh)) / 2)
    val n = c.agrandir(f)
    val q = n.w / c.w - 1
    return n.glisser(c.w * q / 2 * sx, hh * q / 2 * sy)
}

/** Remet l'image entière en gardant sa largeur. */
fun Calque.imageEntiere(): Calque {
    val (bw, bh) = Rendu.dimensions(fichier) ?: return this
    val c = ajusterCadre()
    return c.copy(h = c.w * bh / bw, rg = 0f, rd = 0f, rh = 0f, rb = 0f)
}

/** À appliquer quand le fichier change : les anciens recadrages ne valent plus rien. */
fun Calque.nouvelleImage(f: String, orig: String, plein: Boolean) =
    copy(fichier = f, original = orig, remplir = plein, cadre = false, rg = 0f, rh = 0f, rd = 0f, rb = 0f, teinte = 0)
