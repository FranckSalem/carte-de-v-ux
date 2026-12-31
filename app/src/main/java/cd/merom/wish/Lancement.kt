package cd.merom.wish

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.*
import kotlin.random.Random

private const val DUREE = 6.2f
private fun etape(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun doux(x: Float) = x * x * (3 - 2 * x)
private fun sortie(x: Float) = 1 - (1 - x).pow(3)
private fun rebond(x: Float) = if (x <= 0f) 0f else if (x >= 1f) 1f else 1 + 2.7f * (x - 1).pow(3) + 1.7f * (x - 1).pow(2)

private val Couleurs = listOf(Or, Corail, Color(0xFFB25CE0), Color(0xFF6FD3FF), Color(0xFFFFF1C9))

/**
 * Animation de lancement : une étoile filante traverse la nuit et frappe la carte, la carte s'ouvre,
 * la lumière jaillit, les feux d'artifice éclatent, puis le logo et le nom apparaissent.
 */
@Composable
fun EcranLancement(fin: () -> Unit) {
    val ctx = LocalContext.current
    val logo = ImageBitmap.imageResource(R.drawable.logo)
    val terminer by rememberUpdatedState(fin)
    var t by remember { mutableFloatStateOf(0f) }
    var fini by remember { mutableStateOf(false) }
    fun stop() { if (!fini) { fini = true; terminer() } }
    LaunchedEffect(Unit) {
        var avant = withFrameNanos { it }
        // Une image lente au démarrage ralentit l'animation au lieu de la faire sauter.
        while (t < DUREE) withFrameNanos { t += ((it - avant) / 1e9f).coerceAtMost(.05f); avant = it }
        stop()
    }
    val police = remember { Rendu.police(ctx, "fredoka") }
    val ecriture = remember { Rendu.police(ctx, "pacifico") }
    val etoiles = remember { val r = Random(11); List(130) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Merom Wish" }
        .clickable(remember { MutableInteractionSource() }, null) { stop() }) {
        dessinerLancement(t, logo, police, ecriture, etoiles)
    }
}

private fun trajet(p: Float, w: Float, h: Float, cible: Offset): Offset {
    // courbe de Bézier : départ hors écran en bas à gauche, arrivée sur la carte
    val a = Offset(-w * .15f, h * .92f); val b = Offset(w * .95f, h * .95f); val c = Offset(w * 1.05f, h * .1f)
    val q = 1 - p
    return a * (q * q * q) + b * (3 * q * q * p) + c * (3 * q * p * p) + cible * (p * p * p)
}

private fun etoile(cx: Float, cy: Float, r: Float) = Decors.etoile(cx, cy, r, .52f).asComposePath()

private fun DrawScope.dessinerLancement(t: Float, logo: ImageBitmap, police: android.graphics.Typeface, ecriture: android.graphics.Typeface, etoiles: List<FloatArray>) {
    val w = size.width; val h = size.height
    val u = min(w, h * .6f)
    val centre = Offset(w / 2, h * .42f)
    val alea = Random(5)
    drawRect(Brush.linearGradient(listOf(Color(0xFF0D3558), Color(0xFF17184A), Color(0xFF1B0B3C)), Offset.Zero, Offset(w, h)))

    for (e in etoiles) {
        val a = (.35f + .65f * abs(sin(t * (1 + e[2] * 2) + e[3] * 6))) * etape(t, 0f, .6f)
        drawCircle(Color.White.copy(alpha = a * .8f), u * (.0012f + e[2] * .0032f), Offset(e[0] * w, ((e[1] + t * .006f * (1 + e[2])) % 1f) * h))
    }

    val impact = 1.45f
    val pv = doux(etape(t, .1f, impact))

    // Traînée d'or de l'étoile filante
    val alphaTr = 1 - etape(t, impact, impact + .9f)
    if (alphaTr > 0) for (i in 0 until 70) {
        val q = pv - i * .009f
        if (q <= 0) break
        val pos = trajet(q, w, h, centre)
        val f = 1 - i / 70f
        val d = (alea.nextFloat() - .5f) * u * .05f * (i / 20f)
        drawCircle(Or.copy(alpha = f * .5f * alphaTr), u * .022f * f, pos)
        drawCircle(Color(0xFFFFF1C9).copy(alpha = f * .8f * alphaTr), u * .005f, pos + Offset(d, d * .6f + i * u * .0006f))
    }

    // Rayons et halo après l'ouverture
    val lum = sortie(etape(t, 2.0f, 2.7f)); val lumFin = 1 - .55f * etape(t, 3.4f, 4.6f)
    if (lum > 0) {
        rotate(t * 14f, centre) {
            for (i in 0 until 16) {
                val a = i * PI.toFloat() / 8; val b = .07f + .035f * (i % 3)
                val l = u * (1.1f + .25f * (i % 2)) * lum
                val ch = Path().apply { moveTo(centre.x, centre.y); lineTo(centre.x + cos(a - b) * l, centre.y + sin(a - b) * l); lineTo(centre.x + cos(a + b) * l, centre.y + sin(a + b) * l); close() }
                drawPath(ch, Brush.radialGradient(listOf(Or.copy(alpha = .30f * lum * lumFin), Color.Transparent), centre, l))
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9B0).copy(alpha = .75f * lum * lumFin), Corail.copy(alpha = .22f * lum * lumFin), Color.Transparent), centre, u * .75f), u * .75f, centre)
    }

    // Feux d'artifice
    val tirs = listOf(
        floatArrayOf(.20f, .20f, 2.5f), floatArrayOf(.82f, .15f, 2.75f), floatArrayOf(.12f, .62f, 3.05f), floatArrayOf(.88f, .58f, 3.25f),
        floatArrayOf(.50f, .09f, 3.5f), floatArrayOf(.24f, .87f, 3.8f), floatArrayOf(.78f, .85f, 4.0f), floatArrayOf(.15f, .30f, 4.4f), floatArrayOf(.86f, .32f, 4.65f))
    tirs.forEachIndexed { i, f -> feu(t - f[2], Offset(f[0] * w, f[1] * h), u * (.24f + .06f * (i % 3)), Couleurs[i % 4], i, h, u) }

    // La carte : elle arrive, reçoit l'étoile, puis s'ouvre en perspective
    val vie = rebond(etape(t, .55f, 1.25f)); val part = etape(t, 2.75f, 3.1f)
    if (vie > 0 && part < 1) {
        val choc = if (t > impact) sin((t - impact) * 30) * exp(-(t - impact) * 6) else 0f
        rotate(choc * 7 - 6 * (1 - vie), centre) {
            scale(vie * (1 + .25f * part), centre) { carteQuiSOuvre(centre, u, doux(etape(t, 1.7f, 2.5f)), 1 - part) }
        }
    }

    // L'étoile filante
    if (t < 2.9f) {
        val pos = if (pv < 1) trajet(pv, w, h, centre) else centre + Offset(0f, -u * .1f * doux(etape(t, 1.7f, 2.6f)))
        val r = u * (.045f + .05f * doux(etape(t, 1.7f, 2.6f)) + .008f * sin(t * 9))
        val a = 1 - etape(t, 2.65f, 2.9f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9B0).copy(alpha = .9f * a), Color.Transparent), pos, r * 3.2f), r * 3.2f, pos)
        rotate(pv * 720 + etape(t, 1.7f, 2.6f) * 360, pos) { drawPath(etoile(pos.x, pos.y, r * 1.25f), Brush.linearGradient(listOf(Color(0xFFFFF1C9), Color(0xFFFFA93A)), pos - Offset(r, r), pos + Offset(r, r)), alpha = a) }
        drawPath(Decors.coeur(pos.x, pos.y, r * .38f).asComposePath(), Color.White, alpha = a)
    }
    // Onde et éclair au moment du choc
    val onde = etape(t, impact, impact + .7f)
    if (onde > 0 && onde < 1) drawCircle(Or.copy(alpha = .8f * (1 - onde)), u * .75f * sortie(onde), centre, style = Stroke(u * .02f * (1 - onde)))
    val eclair = etape(t, 2.55f, 2.8f) * (1 - etape(t, 2.8f, 3.3f))

    // Confettis
    val tc = t - 2.7f
    if (tc > 0) for (i in 0 until 120) {
        val a = alea.nextFloat() * 2 * PI.toFloat(); val v = u * (.45f + alea.nextFloat() * 1.0f); val g = alea.nextFloat()
        val x = centre.x + cos(a) * v * (1 - exp(-tc * 1.7f)) + sin(tc * 3 + g * 9) * u * .02f
        val y = centre.y + sin(a) * v * (1 - exp(-tc * 1.7f)) - u * .15f * exp(-tc) + tc * tc * u * .075f
        val l = u * (.012f + g * .012f)
        rotate(tc * 260 * (g - .5f) + g * 360, Offset(x, y)) {
            drawRect(Couleurs[i % 5], Offset(x - l, y - l * .45f * abs(cos(tc * 5 + g * 7))), Size(l * 2, l * .9f * abs(cos(tc * 5 + g * 7))), alpha = 1 - etape(t, 5.2f, 6.1f))
        }
    }

    // Le logo jaillit
    val pl = rebond(etape(t, 2.7f, 3.4f))
    if (pl > 0) {
        val c = (u * .56f * pl * (1 + .012f * sin(t * 3))).toInt().coerceAtLeast(1)
        val hg = Offset(centre.x - c / 2f, centre.y - c / 2f)
        drawCircle(Brush.radialGradient(listOf(Or.copy(alpha = .45f), Color.Transparent), centre, c * .95f), c * .95f, centre)
        drawImage(logo, dstOffset = IntOffset(hg.x.toInt(), hg.y.toInt()), dstSize = IntSize(c, c), filterQuality = FilterQuality.High)
        // reflet qui balaie le logo
        val rf = etape(t, 3.6f, 4.4f)
        if (rf > 0 && rf < 1) {
            val ch = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(hg.x, hg.y, hg.x + c, hg.y + c, c * .2f, c * .2f)) }
            val x = hg.x - c * .4f + c * 1.8f * rf
            clip(ch) { drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .5f), Color.Transparent), Offset(x - c * .2f, hg.y), Offset(x + c * .1f, hg.y + c * .2f)), hg, Size(c.toFloat(), c.toFloat())) }
        }
    }
    if (eclair > 0) drawRect(Color(0xFFFFF6DC).copy(alpha = eclair * .85f))

    // Les vœux, lettre par lettre, en or
    val toile = drawContext.canvas.nativeCanvas
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val mots = "Bonne Année ${anneeVoeux()}"
    p.typeface = ecriture; p.textSize = u * .105f
    val large = p.measureText(mots); var x = (w - large) / 2; val y = centre.y + u * .52f
    val br = -large + (t - 3.2f) * large * .9f
    p.shader = android.graphics.LinearGradient(br, 0f, br + large, 0f, intArrayOf(0xFFFFC04D.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF9A5A.toInt(), 0xFFFFC04D.toInt()), null, android.graphics.Shader.TileMode.MIRROR)
    mots.forEachIndexed { i, ch ->
        val s = etape(t, 3.3f + i * .055f, 3.8f + i * .055f); val l = p.measureText(ch.toString())
        if (s > 0) {
            p.alpha = (255 * s).toInt()
            toile.save(); toile.translate(0f, (1 - rebond(s)) * u * .16f); toile.drawText(ch.toString(), x, y, p); toile.restore()
        }
        x += l
    }
    val sl = etape(t, 4.4f, 5f)
    if (sl > 0) {
        p.shader = null; p.typeface = police; p.textSize = u * .042f; p.color = 0xFFDCE2FF.toInt(); p.alpha = (230 * sl).toInt(); p.textAlign = android.graphics.Paint.Align.CENTER
        toile.drawText("Un vœu pour chacun, à son nom", w / 2, y + u * .1f, p)
    }
}

private inline fun DrawScope.clip(p: Path, f: DrawScope.() -> Unit) { drawContext.canvas.save(); drawContext.canvas.clipPath(p); f(); drawContext.canvas.restore() }

private fun DrawScope.carteQuiSOuvre(c: Offset, u: Float, o: Float, alpha: Float) {
    val l = u * .30f; val ht = u * .40f; val g = c.x - l / 2; val haut = c.y - ht / 2
    val dx = l / 2 * o   // la charnière glisse vers le centre pendant l'ouverture
    // page intérieure
    drawRoundRect(Color(0x55000000), Offset(g + dx + 6, haut + 14), Size(l, ht), androidx.compose.ui.geometry.CornerRadius(u * .02f), alpha = alpha)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF214A86), Color(0xFF1A1650)), Offset(g, haut), Offset(g + l, haut + ht)), Offset(g + dx, haut), Size(l, ht), androidx.compose.ui.geometry.CornerRadius(u * .02f), alpha = alpha)
    // couverture en perspective, de fermée (0°) à grande ouverte (160°)
    val a = o * 160 * PI.toFloat() / 180
    val bx = g + dx + cos(a) * l
    val persp = sin(a) * ht * .16f
    val dehors = a < PI / 2
    val couv = Path().apply { moveTo(g + dx, haut); lineTo(bx, haut - persp); lineTo(bx, haut + ht + persp); lineTo(g + dx, haut + ht); close() }
    drawPath(couv, if (dehors) Brush.linearGradient(listOf(Color(0xFFFFC04D), Color(0xFFFF6B6B), Color(0xFF9B4FC4)), Offset(g + l, haut), Offset(g, haut + ht))
        else Brush.linearGradient(listOf(Color(0xFFFF7E6B), Color(0xFF8A3F86)), Offset(bx, haut), Offset(g + dx, haut + ht)), alpha = alpha)
    drawPath(couv, Color(0xFFFFE1A8), alpha = .7f * alpha, style = Stroke(u * .004f))
}

private fun DrawScope.feu(t: Float, c: Offset, r: Float, couleur: Color, graine: Int, h: Float, u: Float) {
    val monte = .45f
    if (t < -monte || t > 1.7f) return
    if (t < 0) {
        val q = sortie(1 + t / monte); val y = h - (h - c.y) * q
        drawLine(Brush.verticalGradient(listOf(couleur, Color.Transparent), y, y + u * .14f), Offset(c.x, y), Offset(c.x, y + u * .14f), u * .007f, StrokeCap.Round)
        return
    }
    val al = Random(graine + 40)
    val q = 1 - exp(-t * 3.4f); val a = 1 - etape(t, .75f, 1.7f)
    drawCircle(Brush.radialGradient(listOf(couleur.copy(alpha = .5f * (1 - etape(t, 0f, .5f))), Color.Transparent), c, r * 1.2f), r * 1.2f, c)
    for (i in 0 until 54) {
        val an = i * 2 * PI.toFloat() / 54 + al.nextFloat() * .1f; val v = if (i % 3 == 0) .55f else .8f + al.nextFloat() * .25f
        fun p(k: Float) = Offset(c.x + cos(an) * r * v * k, c.y + sin(an) * r * v * k + t * t * r * .16f)
        val s = if (t > .6f) .4f + .6f * abs(sin(t * 22 + i)) else 1f
        drawLine(couleur.copy(alpha = a * .75f), p(q * .78f), p(q), u * .0045f, StrokeCap.Round)
        drawCircle(Color(0xFFFFF6DC).copy(alpha = a * s), u * .005f, p(q))
    }
}
