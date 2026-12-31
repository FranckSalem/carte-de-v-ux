package cd.merom.wish

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun EcranEditeur(vm: App) {
    val ctx = LocalContext.current
    val k = vm.carte
    val sel = k.calques.find { it.id == vm.choisi }
    var fondOuvert by remember { mutableStateOf(false) }
    var decorOuvert by remember { mutableStateOf(false) }
    var signatureOuverte by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var refaire by remember { mutableStateOf(false) }
    var cible by remember { mutableStateOf("") }           // id d'un élément, "fond", "+photo", "+logo"
    var photoRecue by remember { mutableStateOf<Uri?>(null) }

    fun poser(uri: Uri, detourer: Boolean) {
        val c = cible
        vm.importer(uri, detourer) { fichier, original ->
            val coupe = fichier != original
            when (c) {
                "fond" -> vm.changer { it.copy(fondImage = fichier) }
                "+photo" -> vm.ajouter(Calque(type = "image", titre = "Photo", role = "photo", x = k.w / 2f, y = k.h / 2f, w = 420f, h = 520f, fichier = fichier, original = original, remplir = !coupe))
                "+logo" -> vm.ajouter(Calque(type = "image", titre = "Logo", role = "logo", x = k.w / 2f, y = k.h / 2f, w = 180f, h = 180f, fichier = fichier, original = original))
                else -> vm.modifier(c) { it.copy(fichier = fichier, original = original, remplir = it.role == "photo" && !coupe) }
            }
        }
    }
    val choixPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) {
            val photo = cible == "+photo" || k.calques.find { it.id == cible }?.role == "photo"
            if (photo) photoRecue = u else poser(u, false)
        }
    }
    fun prendre(c: String) { cible = c; choixPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    fun galerie() = vm.travail("Enregistrement…") { withContext(Dispatchers.IO) { vm.d.galerie(vm.carte, null) }; vm.dire("Carte enregistrée dans la galerie, dossier Merom Wish.") }
    val permEcrire = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) galerie() else vm.dire("Sans cette autorisation, je ne peux pas enregistrer dans la galerie.") }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Barre(k.nom, { vm.ecran = Ecran.Accueil }) {
            IconButton({ vm.revenir() }, enabled = vm.annuler.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Undo, "Annuler la dernière modification") }
            Button({ vm.sauverMaintenant(); vm.ecran = Ecran.Contacts }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Envoyer", fontWeight = FontWeight.Bold) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Plus d'options") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Enregistrer dans la galerie") }, {
                        menu = false
                        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                            permEcrire.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else galerie()
                    })
                    DropdownMenuItem({ Text("Partager sans nom") }, { menu = false; vm.travail("Préparation…") { val i = withContext(Dispatchers.IO) { vm.d.partager(vm.carte, null) }; ctx.startActivity(i) } })
                    DropdownMenuItem({ Text("Remettre le modèle à zéro") }, { menu = false; refaire = true })
                }
            }
        }
        Toile(vm, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) { c -> if (c.type == "image" && c.fichier.isEmpty()) { if (c.role == "signature") { cible = c.id; signatureOuverte = true } else prendre(c.id) } }

        Surface(color = Panneau, shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 330.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
                // Liste de tous les éléments : même un élément caché ou recouvert reste accessible.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(fondOuvert && sel == null, { vm.choisi = null; fondOuvert = !fondOuvert }, { Text("Fond") }, leadingIcon = { Icon(Icons.Filled.Wallpaper, null, Modifier.size(18.dp)) })
                    k.calques.forEach { c ->
                        FilterChip(c.id == vm.choisi, { vm.choisi = if (vm.choisi == c.id) null else c.id; fondOuvert = false }, { Text(c.titre, color = if (c.visible) Color.White else Doux.copy(alpha = .5f)) })
                    }
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when {
                        sel != null -> PanneauCalque(vm, sel, { prendre(sel.id) }, { cible = sel.id; signatureOuverte = true })
                        fondOuvert -> PanneauFond(vm) { prendre("fond") }
                        else -> {
                            Text("Touche un élément de la carte pour le modifier, glisse-le pour le déplacer, ou pince pour l'agrandir.", color = Doux, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Outil("Texte", Icons.Filled.TextFields) { vm.ajouter(Calque(type = "texte", titre = "Texte", texte = "Mon texte", x = k.w / 2f, y = k.h / 2f, w = 500f, taille = 60f, police = "montserrat_gras", align = "centre", couleur = hex(0xFFFFC04D))) }
                                Outil("Photo", Icons.Filled.AddAPhoto) { prendre("+photo") }
                                Outil("Logo", Icons.Filled.AddPhotoAlternate) { prendre("+logo") }
                                Outil("Signature", Icons.Filled.Draw) { cible = ""; signatureOuverte = true }
                                Outil("Décor", Icons.Filled.AutoAwesome) { decorOuvert = true }
                            }
                        }
                    }
                }
            }
        }
    }

    photoRecue?.let { u ->
        AlertDialog({ photoRecue = null }, { TextButton({ photoRecue = null; poser(u, true) }) { Text("Enlever le fond") } },
            dismissButton = { TextButton({ photoRecue = null; poser(u, false) }) { Text("Garder la photo entière") } },
            title = { Text("Ta photo") }, text = { Text("Enlever le fond laisse seulement la personne, comme sur une affiche. Le travail se fait sur ton téléphone.") })
    }
    if (refaire) AlertDialog({ refaire = false }, { TextButton({ refaire = false; vm.choisi = null; vm.changer { Modeles.neuf(it.modele) } }) { Text("Remettre à zéro") } },
        dismissButton = { TextButton({ refaire = false }) { Text("Garder ma carte") } }, title = { Text("Remettre le modèle à zéro ?") }, text = { Text("Tes textes, photos et couleurs de cette carte seront remplacés par le modèle de départ.") })
    if (decorOuvert) AlertDialog({ decorOuvert = false }, { TextButton({ decorOuvert = false }) { Text("Fermer") } }, title = { Text("Ajouter un décor") }, text = {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FORMES.forEach { (f, n) -> AssistChip({
                decorOuvert = false
                val (lw, lh) = when (f) { "trait" -> 320f to 28f; "bandeau" -> 700f to 110f; "verre" -> 520f to 280f; "etiquette" -> 240f to 84f; "icones" -> 66f to 600f; "stylo" -> 520f to 74f; "rect" -> 300f to 160f; else -> 240f to 240f }
                val c = when (f) { "sapin" -> 0xFF1F7A45; "baies", "coeur", "etiquette" -> 0xFFD8182B; "flocon", "verre" -> 0xFFFFFFFF; "icones", "stylo" -> 0xFF3A3A42; "bandeau" -> 0xFF4A0008; else -> 0xFFFFC04D }
                val c2 = when (f) { "sapin" -> 0xFF0E4D2A; "icones", "stylo", "cadeau", "etiquette" -> 0xFFF2F2F5; "bandeau" -> 0xFFC4101F; "etoile" -> 0xFFC98F12; else -> 0L }
                vm.ajouter(Calque(type = "decor", titre = n, forme = f, x = k.w / 2f, y = k.h / 2f, w = lw, h = lh, couleur = hex(c), couleur2 = hex(c2)))
            }, { Text(n) }) }
        }
    })
    if (signatureOuverte) DialogueSignature({ signatureOuverte = false }) { b ->
        signatureOuverte = false
        val f = vm.d.enregistrer(b)
        if (cible.isEmpty()) vm.ajouter(Calque(type = "image", titre = "Signature", role = "signature", x = k.w / 2f, y = k.h * .8f, w = 300f, h = 150f, fichier = f, original = f))
        else vm.modifier(cible) { it.copy(fichier = f, original = f) }
    }
}

@Composable
private fun Outil(n: String, i: ImageVector, f: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Panneau2).clickable(onClick = f).width(84.dp).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(i, null, tint = Or); Text(n, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
}

private fun contient(c: Calque, b: PointF, p: Offset): Boolean {
    val a = -c.rot * PI.toFloat() / 180; val dx = p.x - c.x; val dy = p.y - c.y
    val x = dx * cos(a) - dy * sin(a); val y = dx * sin(a) + dy * cos(a)
    return abs(x) <= max(b.x / 2, 30f) && abs(y) <= max(b.y / 2, 30f)
}

@Composable
private fun Toile(vm: App, modifier: Modifier, vide: (Calque) -> Unit) {
    val ctx = LocalContext.current
    val k = vm.carte
    val apercu by produceState<Bitmap?>(null, vm.active) {
        snapshotFlow { vm.carte }.conflate().collect { value = vm.rendu(it, 810, null, true) }
    }
    val surVide by rememberUpdatedState(vide)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val e = min(constraints.maxWidth / k.w.toFloat(), constraints.maxHeight / k.h.toFloat())
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val taille = with(dens) { Modifier.size((k.w * e).toDp(), (k.h * e).toDp()) }
        Box(taille.clip(RoundedCornerShape(8.dp)).pointerInput(vm.active, e) {
            awaitEachGesture {
                val bas = awaitFirstDown()
                val p = bas.position / e
                val touches = vm.carte.calques.filter { it.visible && contient(it, Rendu.boite(ctx, it, null), p) }.reversed()
                val avant = vm.choisi
                val prise = touches.find { it.id == avant } ?: touches.firstOrNull()
                var bouge = false; var cumul = Offset.Zero; var zc = 1f; var rc = 0f
                do {
                    val ev = awaitPointerEvent()
                    val pan = ev.calculatePan(); val z = ev.calculateZoom(); val r = ev.calculateRotation()
                    cumul += pan; zc *= z; rc += r
                    if (!bouge && prise != null && (cumul.getDistance() > viewConfiguration.touchSlop || abs(zc - 1) > .04f || abs(rc) > 4f)) {
                        bouge = true; vm.choisi = prise.id; vm.memoriser()
                    }
                    if (bouge && prise != null) vm.modifier(prise.id, false) {
                        it.copy(x = (it.x + pan.x / e).coerceIn(-100f, k.w + 100f), y = (it.y + pan.y / e).coerceIn(-100f, k.h + 100f), rot = it.rot + r).agrandir(z)
                    }
                    ev.changes.forEach { it.consume() }
                } while (ev.changes.any { it.pressed })
                if (!bouge) {
                    // Toucher encore au même endroit choisit l'élément situé dessous.
                    val i = touches.indexOfFirst { it.id == avant }
                    val c = if (touches.isEmpty()) null else touches[(i + 1) % touches.size]
                    vm.choisi = c?.id
                    if (c != null) surVide(c)
                }
            }
        }) {
            apercu?.takeIf { abs(it.width.toFloat() / it.height - k.w.toFloat() / k.h) < .02f }?.let { Image(it.asImageBitmap(), "Ta carte", Modifier.fillMaxSize()) }
            k.calques.find { it.id == vm.choisi }?.let { c ->
                val b = remember(c) { Rendu.boite(ctx, c, null) }
                Canvas(Modifier.fillMaxSize()) {
                    val o = Offset(c.x * e, c.y * e); val s = Size(b.x * e + 8, b.y * e + 8)
                    rotate(c.rot, o) {
                        drawRect(Color(0x99000000), o - Offset(s.width / 2, s.height / 2), s, style = Stroke(5f))
                        drawRect(Or, o - Offset(s.width / 2, s.height / 2), s, style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f))))
                    }
                }
            }
        }
    }
}

fun Calque.agrandir(z: Float): Calque {
    if (z == 1f) return this
    val q = z.coerceIn(.2f, 5f)
    if (w * q !in 20f..3000f) return this
    return copy(w = w * q, h = h * q, taille = if (type == "texte") taille * q else taille)
}

@Composable
private fun Reglage(n: String, v: Float, plage: ClosedFloatingPointRange<Float>, debut: () -> Unit, f: (Float) -> Unit) {
    var enCours by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(n, Modifier.width(84.dp), color = Doux, fontSize = 13.sp)
        Slider(v.coerceIn(plage), { if (!enCours) { enCours = true; debut() }; f(it) }, Modifier.weight(1f), valueRange = plage, onValueChangeFinished = { enCours = false })
    }
}

@Composable
private fun PanneauCalque(vm: App, c: Calque, changerImage: () -> Unit, signer: () -> Unit) {
    fun m(h: Boolean = true, f: (Calque) -> Calque) = vm.modifier(c.id, h, f)
    if (c.type == "texte") key(c.id) {
        var premier by remember { mutableStateOf(true) }
        var saisie by remember { mutableStateOf(c.texte) }
        LaunchedEffect(c.texte) { if (c.texte != saisie) saisie = c.texte }
        OutlinedTextField(saisie, { saisie = it; m(premier) { x -> x.copy(texte = it) }; premier = false }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text(c.titre) }, maxLines = 5)
        if (!c.texte.contains("{nom}")) TextButton({ m { it.copy(texte = (it.texte.trimEnd() + " {nom}").trim()) } }) { Icon(Icons.Filled.PersonAdd, null, Modifier.size(18.dp)); Text("  Ajouter le nom du contact ici") }
        else Text("{nom} sera remplacé par le nom de chaque personne.", color = Or, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            POLICES.forEach { (id, p) -> FilterChip(c.police == id, { m { it.copy(police = id) } }, { Text(p.first, fontFamily = FontFamily(Font(p.second)), fontSize = 16.sp) }) }
        }
        Reglage("Taille", c.taille, 14f..340f, vm::memoriser) { v -> m(false) { val q = v / it.taille; it.copy(taille = v, h = it.h * q) } }
        Reglage("Largeur", c.w, 80f..1300f, vm::memoriser) { v -> m(false) { it.copy(w = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("gauche" to Icons.AutoMirrored.Filled.FormatAlignLeft, "centre" to Icons.Filled.FormatAlignCenter, "droite" to Icons.AutoMirrored.Filled.FormatAlignRight).forEach { (a, i) ->
                FilterChip(c.align == a, { m { it.copy(align = a) } }, { Icon(i, "Aligner : $a") })
            }
            FilterChip(c.ombre, { m { it.copy(ombre = !it.ombre) } }, { Text("Ombre") })
        }
        Couleurs("Couleur", c.couleur) { v -> m { it.copy(couleur = v) } }
        Couleurs("Dégradé vers", c.couleur2, true) { v -> m { it.copy(couleur2 = v) } }
    }
    if (c.type == "image") {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.role == "signature") Button(signer) { Text("Signer au doigt") }
            Button(changerImage) { Text(if (c.fichier.isEmpty()) "Choisir une image" else "Changer l'image") }
            if (c.fichier.isNotEmpty()) {
                if (c.fichier == c.original) FilledTonalButton({
                    vm.travail("Je découpe la photo…") {
                        val f = withContext(Dispatchers.Default) { vm.d.enleverFond(c.original) }
                        if (f == null) vm.dire("Je n'ai pas trouvé de personne sur cette image.") else m { it.copy(fichier = f, remplir = false) }
                    }
                }) { Text("Enlever le fond") }
                else FilledTonalButton({ m { it.copy(fichier = it.original, remplir = it.role == "photo") } }) { Text("Remettre le fond") }
            }
        }
        if (c.fichier.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("rect" to "Normal", "arrondi" to "Coins ronds", "cercle" to "Cercle").forEach { (a, n) -> FilterChip(c.masque == a, { m { it.copy(masque = a) } }, { Text(n) }) }
            FilterChip(c.remplir, { m { it.copy(remplir = !it.remplir) } }, { Text("Remplir le cadre") })
        }
    }
    if (c.type == "decor") {
        Couleurs("Couleur", c.couleur) { v -> m { it.copy(couleur = v) } }
        if (c.forme !in setOf("verre", "flocon", "feux", "baies", "etoile_floue")) Couleurs("Deuxième couleur", c.couleur2, true) { v -> m { it.copy(couleur2 = v) } }
    }
    if (c.type != "texte") {
        Reglage("Taille", c.w, 40f..1400f, vm::memoriser) { v -> m(false) { it.agrandir(v / it.w) } }
        Reglage("Hauteur", c.h, 3f..1400f, vm::memoriser) { v -> m(false) { it.copy(h = v) } }
    }
    Reglage("Rotation", ((c.rot % 360) + 540) % 360 - 180, -180f..180f, vm::memoriser) { v -> m(false) { it.copy(rot = if (abs(v) < 3) 0f else v) } }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AssistChip({ m { it.copy(visible = !it.visible) } }, { Text(if (c.visible) "Cacher" else "Afficher") })
        AssistChip({ vm.ajouter(c.copy(id = java.util.UUID.randomUUID().toString(), x = c.x + 40, y = c.y + 40)) }, { Text("Dupliquer") })
        AssistChip({ vm.changer { k -> k.copy(calques = k.calques.filter { it.id != c.id } + c) } }, { Text("Premier plan") })
        AssistChip({ vm.changer { k -> k.copy(calques = listOf(c) + k.calques.filter { it.id != c.id }) } }, { Text("Arrière-plan") })
        AssistChip({ vm.choisi = null; vm.changer { k -> k.copy(calques = k.calques.filter { it.id != c.id }) } }, { Text("Supprimer", color = Corail) })
    }
}

@Composable
private fun PanneauFond(vm: App, image: () -> Unit) {
    val k = vm.carte
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(image) { Text("Mettre une image") }
        if (k.fondImage.isNotEmpty()) FilledTonalButton({ vm.changer { it.copy(fondImage = "") } }) { Text("Retirer l'image") }
    }
    if (k.fondImage.isNotEmpty()) Reglage("Assombrir", k.voile, 0f..0.9f, vm::memoriser) { v -> vm.changer(false) { it.copy(voile = v) } }
    else {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("nuit" to "Nuit", "duo" to "Deux parts", "hiver" to "Hiver", "fete" to "Fête", "degrade" to "Dégradé", "uni" to "Uni").forEach { (f, n) -> FilterChip(k.fond == f, { vm.changer { it.copy(fond = f) } }, { Text(n) }) }
        }
        Couleurs("Couleur 1", k.c1) { v -> vm.changer { it.copy(c1 = v) } }
        Couleurs("Couleur 2", k.c2) { v -> vm.changer { it.copy(c2 = v) } }
    }
}

@Composable
private fun DialogueSignature(fermer: () -> Unit, valider: (Bitmap) -> Unit) {
    val traits = remember { mutableStateListOf<List<Offset>>() }
    var encre by remember { mutableIntStateOf(0xFF124A80.toInt()) }
    var dim by remember { mutableStateOf(Size(1f, 1f)) }
    fun chemin(l: List<Offset>) = android.graphics.Path().apply {
        moveTo(l[0].x, l[0].y)
        for (i in 1 until l.size) quadTo(l[i - 1].x, l[i - 1].y, (l[i - 1].x + l[i].x) / 2, (l[i - 1].y + l[i].y) / 2)
        lineTo(l.last().x + .1f, l.last().y)
    }
    Dialog(fermer) {
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Panneau).padding(18.dp)) {
            Text("Signe avec ton doigt", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Canvas(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).background(if (Color(encre).luminance() > .6f) Color(0xFF3A3F66) else Color.White)
                .pointerInput(Unit) { detectDragGestures(onDragStart = { traits.add(listOf(it)) }) { ch, _ -> if (traits.isNotEmpty()) traits[traits.lastIndex] = traits.last() + ch.position } }) {
                dim = size
                traits.forEach { drawPath(chemin(it).asComposePath(), Color(encre), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            }
            Couleurs("Encre", encre) { encre = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ traits.clear() }) { Text("Effacer") }
                TextButton(fermer) { Text("Annuler") }
                Button({
                    val b = Bitmap.createBitmap(dim.width.toInt(), dim.height.toInt(), Bitmap.Config.ARGB_8888)
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = encre; style = android.graphics.Paint.Style.STROKE; strokeWidth = 9f; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND }
                    val cv = android.graphics.Canvas(b); traits.forEach { cv.drawPath(chemin(it), p) }
                    val tout = traits.flatten()
                    val g = (tout.minOf { it.x } - 12).toInt().coerceIn(0, b.width - 2); val h = (tout.minOf { it.y } - 12).toInt().coerceIn(0, b.height - 2)
                    val d = (tout.maxOf { it.x } + 12).toInt().coerceIn(g + 1, b.width); val bs = (tout.maxOf { it.y } + 12).toInt().coerceIn(h + 1, b.height)
                    valider(Bitmap.createBitmap(b, g, h, d - g, bs - h))
                }, enabled = traits.isNotEmpty()) { Text("Valider") }
            }
        }
    }
}
