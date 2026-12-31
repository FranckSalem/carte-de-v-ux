package cd.merom.wish

import android.content.Context
import android.graphics.*
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import java.io.File
import kotlin.math.*
import kotlin.random.Random

val POLICES = linkedMapOf(
    "montserrat" to ("Montserrat" to R.font.montserrat),
    "montserrat_gras" to ("Montserrat gras" to R.font.montserrat_gras),
    "poppins" to ("Poppins" to R.font.poppins),
    "fredoka" to ("Fredoka" to R.font.fredoka),
    "unbounded" to ("Unbounded" to R.font.unbounded),
    "lilita" to ("Lilita" to R.font.lilita),
    "playfair" to ("Playfair" to R.font.playfair),
    "pacifico" to ("Pacifico" to R.font.pacifico),
    "dancing" to ("Dancing" to R.font.dancing),
    "great_vibes" to ("Great Vibes" to R.font.great_vibes),
)

val FORMES = linkedMapOf(
    "etoile" to "Étoile", "etoile_floue" to "Étoile floue", "coeur" to "Cœur", "feux" to "Feu d'artifice",
    "sapin" to "Sapin", "baies" to "Baies", "flocon" to "Flocon", "cadeau" to "Cadeau", "etiquette" to "Étiquette",
    "trait" to "Trait", "bandeau" to "Bandeau", "verre" to "Encadré", "rect" to "Rectangle", "cercle" to "Cercle",
    "icones" to "Icônes", "stylo" to "Stylo",
)

/** Dessine les cartes : le même code sert à l'aperçu, aux miniatures et à l'image envoyée. */
object Rendu {
    private val images = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun police(ctx: Context, cle: String): Typeface =
        ResourcesCompat.getFont(ctx, POLICES[cle]?.second ?: R.font.montserrat) ?: Typeface.DEFAULT

    private fun image(chemin: String): Bitmap? {
        if (chemin.isBlank()) return null
        images.get(chemin)?.let { return it }
        if (!File(chemin).exists()) return null
        return BitmapFactory.decodeFile(chemin)?.also { images.put(chemin, it) }
    }

    fun dimensions(chemin: String): Pair<Float, Float>? = image(chemin)?.let { it.width.toFloat() to it.height.toFloat() }

    /** Remplace {nom} ; sans nom, les lignes qui le contiennent disparaissent (sauf dans l'éditeur). */
    fun texteFinal(texte: String, nom: String?, editeur: Boolean): String = when {
        !texte.contains("{nom}") -> texte
        !nom.isNullOrBlank() -> texte.replace("{nom}", nom.trim())
        editeur -> texte.replace("{nom}", "Nom du contact")
        else -> texte.lines().filterNot { it.contains("{nom}") }.joinToString("\n").trim('\n')
    }

    private fun mise(ctx: Context, c: Calque, texte: String): Pair<StaticLayout, TextPaint> {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        p.typeface = police(ctx, c.police)
        p.color = c.couleur
        p.letterSpacing = c.espace
        val largeur = max(20, c.w.toInt())
        var taille = c.taille
        while (true) {
            p.textSize = taille
            val l = StaticLayout.Builder.obtain(texte, 0, texte.length, p, largeur)
                .setAlignment(when (c.align) {
                    "centre" -> Layout.Alignment.ALIGN_CENTER
                    "droite" -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                })
                .setLineSpacing(0f, c.interligne)
                .setIncludePad(false)
                .apply { if (Build.VERSION.SDK_INT >= 29) setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY) }
                .build()
            val motTropLong = texte.split(' ', '\n').any { p.measureText(it) > largeur }
            // Un nom ou un message plus long que prévu rétrécit au lieu de déborder.
            if (taille < 9f || (!motTropLong && (c.h <= 0f || l.height <= c.h))) return l to p
            taille *= 0.95f
        }
    }

    /** Taille réelle d'un élément, pour le cadre de sélection. */
    fun boite(ctx: Context, c: Calque, nom: String?): PointF =
        if (c.type == "texte") {
            val t = texteFinal(c.texte, nom, true)
            PointF(c.w, max(30f, mise(ctx, c, t.ifEmpty { " " }).first.height.toFloat()))
        } else PointF(c.w, c.h)

    fun bitmap(ctx: Context, carte: Carte, largeur: Int, nom: String?, editeur: Boolean): Bitmap {
        val e = largeur.toFloat() / carte.w
        val b = Bitmap.createBitmap(largeur, (carte.h * e).roundToInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.scale(e, e)
        fond(cv, carte)
        carte.calques.filter { it.visible }.forEach { calque(ctx, cv, it, nom, editeur) }
        return b
    }

    private fun calque(ctx: Context, cv: Canvas, c: Calque, nom: String?, editeur: Boolean) {
        cv.save()
        cv.translate(c.x, c.y)
        cv.rotate(c.rot)
        when (c.type) {
            "texte" -> {
                val t = texteFinal(c.texte, nom, editeur)
                if (t.isNotBlank()) {
                    val (l, p) = mise(ctx, c, t)
                    cv.translate(-c.w / 2, -l.height / 2f)
                    if (c.couleur2 != 0) p.shader = LinearGradient(0f, 0f, c.w * 0.25f, l.height.toFloat(), c.couleur, c.couleur2, Shader.TileMode.CLAMP)
                    if (c.ombre) p.setShadowLayer(c.taille * 0.12f, 0f, c.taille * 0.06f, 0x99000000.toInt())
                    l.draw(cv)
                }
            }
            "image" -> dessinerImage(cv, c, editeur)
            else -> Decors.dessiner(cv, c)
        }
        cv.restore()
    }

    private fun dessinerImage(cv: Canvas, c: Calque, editeur: Boolean) {
        val r = RectF(-c.w / 2, -c.h / 2, c.w / 2, c.h / 2)
        val b = image(c.fichier)
        if (b == null) { if (editeur) emplacement(cv, r, c.role); return }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (c.teinte != 0) p.colorFilter = PorterDuffColorFilter(c.teinte, PorterDuff.Mode.SRC_IN)
        val ex = c.w / b.width; val ey = c.h / b.height
        val e = if (c.remplir) max(ex, ey) else min(ex, ey)
        val lw = b.width * e; val lh = b.height * e
        // Une photo se pose sur le bas du cadre, un logo se centre.
        val haut = if (c.role == "photo" && !c.remplir) r.bottom - lh else -lh / 2
        val dest = if (c.cadre) r else RectF(-lw / 2, haut, lw / 2, haut + lh)
        val source = if (!c.cadre) null else Rect((c.rg * b.width).roundToInt(), (c.rh * b.height).roundToInt(),
            max((c.rg * b.width).roundToInt() + 1, ((1 - c.rd) * b.width).roundToInt()), max((c.rh * b.height).roundToInt() + 1, ((1 - c.rb) * b.height).roundToInt()))
        val zone = if (c.remplir) r else dest
        val m = min(zone.width(), zone.height())
        val forme = Path().apply {
            when (c.masque) {
                "cercle" -> addCircle(zone.centerX(), zone.centerY(), m / 2, Path.Direction.CW)
                "arrondi" -> addRoundRect(zone, m * .12f, m * .12f, Path.Direction.CW)
                else -> addRect(zone, Path.Direction.CW)
            }
        }
        cv.save()
        if (c.remplir || c.masque != "rect") cv.clipPath(forme)
        cv.drawBitmap(b, source, dest, p)
        cv.restore()
        if (c.contour > 0) cv.drawPath(forme, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = c.contour; color = c.couleur; strokeJoin = Paint.Join.MITER
        })
    }

    private fun emplacement(cv: Canvas, r: RectF, role: String) {
        val gris = 0xFF8C93AD.toInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (role == "photo") {
            p.color = 0xE6A9B0C8.toInt()
            val rt = r.width() * .2f
            val cy = r.top + r.height() * .27f
            cv.drawCircle(0f, cy, rt, p)
            cv.save(); cv.clipRect(r)
            cv.drawRoundRect(RectF(-r.width() * .42f, cy + rt * 1.25f, r.width() * .42f, r.bottom + 200), r.width() * .26f, r.width() * .26f, p)
            cv.restore()
            p.color = 0xFF2A2F4A.toInt(); p.textAlign = Paint.Align.CENTER; p.textSize = 34f; p.isFakeBoldText = true
            cv.drawText("Touche pour", 0f, cy + rt * 2.3f, p)
            cv.drawText("ajouter ta photo", 0f, cy + rt * 2.3f + 42, p)
            return
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = gris; p.pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        cv.drawRoundRect(r, 16f, 16f, p)
        p.style = Paint.Style.FILL; p.pathEffect = null; p.textAlign = Paint.Align.CENTER
        val m = if (role == "signature") "Signature" else "LOGO"
        p.textSize = min(r.height() * .3f, r.width() / m.length * 1.4f)
        cv.drawText(m, 0f, p.textSize * .35f, p)
    }

    private fun fond(cv: Canvas, k: Carte) {
        val w = k.w.toFloat(); val h = k.h.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val im = image(k.fondImage)
        if (im != null) {
            val e = max(w / im.width, h / im.height)
            val lw = im.width * e; val lh = im.height * e
            cv.drawBitmap(im, null, RectF((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2), p)
            p.color = Color.argb((k.voile * 255).toInt().coerceIn(0, 255), 0, 0, 0)
            cv.drawRect(0f, 0f, w, h, p)
            return
        }
        val alea = Random(7)
        fun lueur(x: Float, y: Float, r: Float, c: Int) {
            p.shader = RadialGradient(x, y, r, c, c and 0xFFFFFF, Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, r, p); p.shader = null
        }
        when (k.fond) {
            "nuit" -> {
                cv.drawColor(k.c1)
                cv.save(); cv.rotate(-32f, w * .62f, h * .2f)
                cv.scale(1f, .32f, w * .62f, h * .2f)
                lueur(w * .62f, h * .2f, w * .52f, k.c2); cv.restore()
                lueur(w * .95f, h * .98f, w * .5f, (k.c2 and 0xFFFFFF) or 0x77000000)
                p.color = 0x0DFFFFFF
                repeat(5000) { cv.drawCircle(alea.nextFloat() * w, alea.nextFloat() * h, 1.1f, p) }
            }
            "duo" -> {
                cv.drawColor(k.c2)
                p.shader = LinearGradient(0f, 0f, w * .72f, h, eclaircir(k.c1, .12f), k.c1, Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w * .7f, h, p); p.shader = null
            }
            "hiver" -> {
                p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(k.c2, k.c1, k.c1, k.c2), floatArrayOf(0f, .35f, .65f, 1f), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p); p.shader = null
                lueur(w * .45f, h * .1f, w * .16f, 0x558FA0E8)
                lueur(w * .02f, h * .75f, w * .3f, 0x557FA6E0)
                p.color = Color.WHITE
                repeat(90) { p.alpha = 120 + alea.nextInt(135); cv.drawCircle(alea.nextFloat() * w, alea.nextFloat() * h, 2f + alea.nextFloat() * 6f, p) }
                Decors.flocon(cv, w * .05f, h * .05f, 80f, 0xB0FFFFFF.toInt())
                Decors.flocon(cv, w * .93f, h * .9f, 110f, 0xB0FFFFFF.toInt())
            }
            "fete" -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, k.c1, k.c2, Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p); p.shader = null
                Decors.feux(cv, w * .2f, h * .16f, 170f, 0xFFFFC857.toInt(), 1)
                Decors.feux(cv, w * .82f, h * .12f, 140f, 0xFFFF5C8A.toInt(), 2)
                Decors.feux(cv, w * .85f, h * .8f, 120f, 0xFF6FD3FF.toInt(), 3)
                val cs = intArrayOf(0xFFFFC857.toInt(), 0xFFFF5C8A.toInt(), 0xFF6FD3FF.toInt(), -1)
                repeat(110) {
                    p.color = cs[it % 4]; p.alpha = 170
                    cv.save(); cv.translate(alea.nextFloat() * w, alea.nextFloat() * h); cv.rotate(alea.nextFloat() * 360)
                    cv.drawRect(-7f, -3f, 7f, 3f, p); cv.restore()
                }
            }
            "degrade" -> {
                p.shader = LinearGradient(0f, 0f, w, h, k.c1, k.c2, Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p); p.shader = null
            }
            else -> cv.drawColor(k.c1)
        }
    }

    fun eclaircir(c: Int, f: Float) = Color.rgb(
        (Color.red(c) + (255 - Color.red(c)) * f).toInt(),
        (Color.green(c) + (255 - Color.green(c)) * f).toInt(),
        (Color.blue(c) + (255 - Color.blue(c)) * f).toInt())
}

/** Décors dessinés par le code : aucune image extérieure. */
object Decors {
    fun etoile(cx: Float, cy: Float, r: Float, creux: Float = .5f, n: Int = 5) = Path().apply {
        for (i in 0 until n * 2) {
            val a = -PI / 2 + i * PI / n
            val q = if (i % 2 == 0) r else r * creux
            val x = cx + (cos(a) * q).toFloat(); val y = cy + (sin(a) * q).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    fun coeur(cx: Float, cy: Float, r: Float) = Path().apply {
        moveTo(cx, cy + r * .9f)
        cubicTo(cx - r * 1.5f, cy - r * .1f, cx - r * .8f, cy - r * 1.1f, cx, cy - r * .35f)
        cubicTo(cx + r * .8f, cy - r * 1.1f, cx + r * 1.5f, cy - r * .1f, cx, cy + r * .9f)
        close()
    }

    fun flocon(cv: Canvas, x: Float, y: Float, r: Float, c: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.STROKE; strokeWidth = r * .09f; strokeCap = Paint.Cap.ROUND }
        cv.save(); cv.translate(x, y)
        repeat(6) {
            cv.drawLine(0f, 0f, 0f, -r, p)
            for (f in floatArrayOf(.45f, .7f)) {
                cv.drawLine(0f, -r * f, -r * .22f, -r * (f + .2f), p); cv.drawLine(0f, -r * f, r * .22f, -r * (f + .2f), p)
            }
            cv.rotate(60f)
        }
        cv.restore()
    }

    fun feux(cv: Canvas, x: Float, y: Float, r: Float, c: Int, graine: Int) {
        val al = Random(graine)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeWidth = r * .022f }
        repeat(40) {
            val a = it * 2 * PI / 40 + al.nextFloat() * .08
            val q = r * (.65f + al.nextFloat() * .35f)
            val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
            p.shader = LinearGradient(x + dx * q * .2f, y + dy * q * .2f, x + dx * q, y + dy * q, c and 0xFFFFFF, c, Shader.TileMode.CLAMP)
            cv.drawLine(x + dx * q * .2f, y + dy * q * .2f, x + dx * q, y + dy * q, p)
            p.shader = null; p.color = Rendu.eclaircir(c, .5f)
            cv.drawCircle(x + dx * q, y + dy * q, r * .022f, p)
        }
    }

    fun dessiner(cv: Canvas, c: Calque) {
        val w = c.w; val h = c.h
        val r = RectF(-w / 2, -h / 2, w / 2, h / 2)
        val c2 = if (c.couleur2 != 0) c.couleur2 else c.couleur
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.couleur }
        fun lin(x0: Float, y0: Float, x1: Float, y1: Float, a: Int = c.couleur, b: Int = c2) { p.color = -0x1000000; p.shader = LinearGradient(x0, y0, x1, y1, a, b, Shader.TileMode.CLAMP) }
        val m = min(w, h) / 2
        when (c.forme) {
            "rect" -> { lin(r.left, r.top, r.right, r.bottom); cv.drawRect(r, p) }
            "cercle" -> { lin(r.left, r.top, r.right, r.bottom); cv.drawOval(r, p) }
            "bandeau" -> {
                p.maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL); p.color = 0x66000000
                cv.drawRect(r.left, r.top + 12, r.right, r.bottom + 12, p); p.maskFilter = null
                lin(r.left, 0f, r.right, 0f); cv.drawRect(r, p)
            }
            "trait" -> {
                val ch = Path().apply {
                    moveTo(r.left, r.bottom * .6f); quadTo(0f, r.top * 1.6f, r.right, r.bottom * .6f); quadTo(0f, r.top * .1f, r.left, r.bottom * .6f); close()
                }
                lin(r.left, 0f, r.right, 0f); cv.drawPath(ch, p)
            }
            "verre" -> {
                val a = m * .16f
                p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, (c.couleur and 0xFFFFFF) or 0x2E000000, (c.couleur and 0xFFFFFF) or 0x10000000, Shader.TileMode.CLAMP)
                p.color = -0x1000000; cv.drawRoundRect(r, a, a, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f
                p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, (c.couleur and 0xFFFFFF) or 0x99000000.toInt(), (c.couleur and 0xFFFFFF) or 0x33000000, Shader.TileMode.CLAMP)
                cv.drawRoundRect(r, a, a, p)
            }
            "coeur" -> { lin(r.left, r.top, r.right, r.bottom); cv.drawPath(coeur(0f, 0f, m * .95f), p) }
            "etoile" -> {
                val s = etoile(0f, m * .05f, m * .95f, .52f)
                val arrondi = CornerPathEffect(m * .22f)
                p.pathEffect = arrondi
                lin(-m, -m, m, m, Rendu.eclaircir(c.couleur, .35f), c2); cv.drawPath(s, p)
                cv.save(); cv.clipPath(etoile(0f, m * .05f, m * .9f, .52f))
                p.shader = null; p.pathEffect = null
                for (i in 0 until 5) { // facettes claires, donne du relief
                    val a = -PI / 2 + i * 2 * PI / 5; val b = a + PI / 5
                    p.color = 0x38FFFFFF
                    cv.drawPath(Path().apply {
                        moveTo(0f, m * .05f); lineTo((cos(a) * m * .95).toFloat(), (m * .05 + sin(a) * m * .95).toFloat())
                        lineTo((cos(b) * m * .5).toFloat(), (m * .05 + sin(b) * m * .5).toFloat()); close() }, p)
                }
                cv.restore()
            }
            "etoile_floue" -> {
                p.maskFilter = BlurMaskFilter(m * .1f, BlurMaskFilter.Blur.NORMAL); p.pathEffect = CornerPathEffect(m * .15f)
                lin(-m, -m, m, m, Rendu.eclaircir(c.couleur, .4f), c.couleur); cv.drawPath(etoile(0f, 0f, m * .9f, .45f), p)
            }
            "flocon" -> flocon(cv, 0f, 0f, m, c.couleur)
            "feux" -> feux(cv, 0f, 0f, m, c.couleur, 5)
            "sapin" -> sapin(cv, m, c.couleur, c2)
            "baies" -> {
                for ((x, y) in listOf(-.42f to .1f, .4f to -.25f, .25f to .5f)) {
                    val q = m * .42f
                    p.shader = RadialGradient(x * m - q * .3f, y * m - q * .35f, q * 1.5f, Rendu.eclaircir(c.couleur, .45f), c.couleur, Shader.TileMode.CLAMP)
                    p.color = -0x1000000; cv.drawCircle(x * m, y * m, q, p); p.shader = null
                    p.color = 0xAAFFFFFF.toInt(); cv.drawCircle(x * m - q * .35f, y * m - q * .4f, q * .14f, p)
                }
            }
            "cadeau" -> {
                val a = m * .1f
                lin(r.left, r.top, r.right, r.bottom, Rendu.eclaircir(c.couleur, .25f), c.couleur)
                cv.drawRoundRect(RectF(r.left, r.top + h * .25f, r.right, r.bottom), a, a, p)
                p.shader = null; p.color = c2
                cv.drawRect(-w * .07f, r.top + h * .25f, w * .07f, r.bottom, p)
                cv.drawRect(r.left, h * .08f, r.right, h * .08f + w * .13f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = w * .06f; p.strokeJoin = Paint.Join.ROUND
                val y = r.top + h * .25f
                cv.drawPath(Path().apply {
                    moveTo(0f, y); cubicTo(-w * .4f, y - h * .3f, -w * .42f, y + h * .08f, 0f, y)
                    cubicTo(w * .4f, y - h * .3f, w * .42f, y + h * .08f, 0f, y) }, p)
            }
            "etiquette" -> {
                val a = h * .16f
                val ch = Path().apply {
                    moveTo(r.left, 0f); lineTo(r.left + h * .42f, r.top); lineTo(r.right - a, r.top); quadTo(r.right, r.top, r.right, r.top + a)
                    lineTo(r.right, r.bottom - a); quadTo(r.right, r.bottom, r.right - a, r.bottom); lineTo(r.left + h * .42f, r.bottom); close() }
                p.maskFilter = BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL); p.color = 0x55000000
                cv.save(); cv.translate(3f, 7f); cv.drawPath(ch, p); cv.restore(); p.maskFilter = null
                lin(0f, r.top, 0f, r.bottom, Rendu.eclaircir(c.couleur, .12f), c.couleur); cv.drawPath(ch, p); p.shader = null
                p.color = if (c.couleur2 != 0) c.couleur2 else -1; cv.drawCircle(r.left + h * .42f, 0f, h * .1f, p)
            }
            "icones" -> icones(cv, r, c.couleur, c2)
            "stylo" -> stylo(cv, r, c.couleur, c2)
        }
    }

    private fun sapin(cv: Canvas, m: Float, a: Int, b: Int) {
        val al = Random(3)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
        fun branche(x0: Float, y0: Float, angle: Float, lg: Float) {
            cv.save(); cv.translate(x0, y0); cv.rotate(angle)
            p.color = 0xFF6B4A2B.toInt(); p.strokeWidth = m * .022f; cv.drawLine(0f, 0f, lg, 0f, p)
            p.strokeWidth = m * .024f
            val n = 46
            for (i in 0 until n) {
                val t = i / (n - 1f); val q = m * .3f * (1f - t * .55f)
                for (s in intArrayOf(-1, 1)) {
                    p.color = if (al.nextFloat() < .55f) a else b
                    val dx = q * (.75f + al.nextFloat() * .2f); val dy = s * q * (.55f + al.nextFloat() * .25f)
                    cv.drawLine(lg * t, 0f, lg * t + dx, dy, p)
                }
            }
            cv.restore()
        }
        branche(m * .95f, -m * .6f, 150f, m * 1.35f)
        branche(m * .95f, -m * .5f, 112f, m * 1.25f)
        branche(m * .8f, -m * .95f, 176f, m * 1.2f)
    }

    private fun icones(cv: Canvas, r: RectF, fond: Int, trait: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fond }
        val w = r.width(); cv.drawRoundRect(r, w * .22f, w * .22f, p)
        p.color = trait; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        val n = max(3, (r.height() / (w * 1.32f)).toInt()); val q = w * .25f
        for (i in 0 until n) {
            cv.save(); cv.translate(0f, r.top + r.height() * (i + .5f) / n)
            p.style = Paint.Style.STROKE; p.strokeWidth = w * .05f
            when (i % 8) {
                0 -> cv.drawPath(etoile(0f, 0f, q * 1.1f), p)
                1 -> { cv.drawRect(-q, -q * .35f, q, q, p); cv.drawLine(0f, -q * .35f, 0f, q, p); cv.drawCircle(-q * .4f, -q * .7f, q * .35f, p); cv.drawCircle(q * .4f, -q * .7f, q * .35f, p) }
                2 -> { p.style = Paint.Style.FILL; cv.drawPath(coeur(0f, 0f, q), p) }
                3 -> { cv.drawCircle(-q * .4f, q * .6f, q * .4f, p); cv.drawLine(0f, q * .6f, 0f, -q, p); cv.drawLine(0f, -q, q * .7f, -q * .6f, p) }
                4 -> flocon(cv, 0f, 0f, q * 1.15f, trait)
                5 -> { cv.drawRoundRect(RectF(-q * 1.1f, -q * .75f, q * 1.1f, q * .75f), 4f, 4f, p); cv.drawLine(-q * 1.1f, -q * .7f, 0f, q * .15f, p); cv.drawLine(q * 1.1f, -q * .7f, 0f, q * .15f, p) }
                6 -> { cv.drawPath(Path().apply { moveTo(-q, q * .6f); quadTo(-q * .65f, q * .1f, -q * .65f, -q * .3f); quadTo(-q * .5f, -q, 0f, -q); quadTo(q * .5f, -q, q * .65f, -q * .3f); quadTo(q * .65f, q * .1f, q, q * .6f); close() }, p); cv.drawCircle(0f, q * .95f, q * .15f, p) }
                else -> { cv.drawCircle(0f, 0f, q, p); cv.drawLine(0f, 0f, 0f, -q * .65f, p); cv.drawLine(0f, 0f, q * .45f, q * .2f, p) }
            }
            cv.restore()
        }
    }

    private fun stylo(cv: Canvas, r: RectF, a: Int, b: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val h = r.height(); val corps = r.right - h * 1.7f
        p.color = 0x77000000; p.maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
        cv.drawRoundRect(RectF(r.left, r.top + 22, corps + h, r.bottom + 22), h / 2, h / 2, p); p.maskFilter = null; p.color = -0x1000000
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(Rendu.eclaircir(a, .15f), Rendu.eclaircir(a, .5f), a, 0xFF0C0C10.toInt()), floatArrayOf(0f, .25f, .6f, 1f), Shader.TileMode.CLAMP)
        cv.drawRoundRect(RectF(r.left, r.top, corps, r.bottom), h * .3f, h * .3f, p)
        cv.drawPath(Path().apply { moveTo(corps - h * .3f, r.top); lineTo(corps, r.top); lineTo(corps + h, r.top + h * .3f); lineTo(corps + h, r.bottom - h * .3f); lineTo(corps, r.bottom); lineTo(corps - h * .3f, r.bottom); close() }, p)
        // plume dorée
        p.shader = LinearGradient(0f, -h * .2f, 0f, h * .2f, 0xFFFFE08A.toInt(), 0xFFB67A14.toInt(), Shader.TileMode.CLAMP)
        cv.drawPath(Path().apply { moveTo(corps + h, -h * .2f); quadTo(corps + h * 1.4f, -h * .22f, r.right, 0f); quadTo(corps + h * 1.4f, h * .22f, corps + h, h * .2f); close() }, p)
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(b, -1, b), null, Shader.TileMode.CLAMP)
        cv.drawRect(corps - h * .5f, r.top, corps - h * .32f, r.bottom, p); cv.drawRect(corps - h * 3f, r.top, corps - h * 2.9f, r.bottom, p)
        p.shader = null
    }
}
