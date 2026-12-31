package cd.merom.wish

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Attente(m: String) = Box(Modifier.fillMaxSize().background(Color(0xAA0A0B20)).clickable(enabled = true) {}, Alignment.Center) {
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Panneau).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Or); Spacer(Modifier.height(16.dp)); Text(m, color = Color.White)
    }
}

@Composable
fun Barre(titre: String, retour: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(retour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
        Text(titre, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }

@Composable
fun GrosBouton(texte: String, icone: ImageVector, modifier: Modifier = Modifier, actif: Boolean = true, couleur: Color = Or, action: () -> Unit) =
    Button(action, modifier.heightIn(min = 52.dp), enabled = actif, shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(couleur, Nuit, Panneau2, Doux)) {
        Icon(icone, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(texte, fontWeight = FontWeight.Bold)
    }

@Composable
fun Miniature(vm: App, k: Carte, nom: String?, largeur: Int, modifier: Modifier = Modifier, editeur: Boolean = true) {
    val b by produceState<Bitmap?>(null, k, nom) { value = vm.rendu(k, largeur, nom, editeur) }
    Box(modifier.aspectRatio(k.w.toFloat() / k.h).clip(RoundedCornerShape(14.dp)).background(Panneau2)) {
        b?.let { Image(it.asImageBitmap(), "Aperçu de la carte ${k.nom}", Modifier.fillMaxSize()) }
    }
}

@Composable
fun EcranAccueil(vm: App) {
    var apropos by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Merom Wish", style = MaterialTheme.typography.headlineSmall)
                Text("Choisis une carte pour commencer", color = Doux, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton({ apropos = true }) { Icon(Icons.Filled.Info, "À propos") }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panneau).clickable { vm.ecran = Ecran.Contacts }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Contacts, null, tint = Or)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Mes destinataires", fontWeight = FontWeight.Bold)
                val n = vm.contacts.count { it.choisi }
                Text(if (n == 0) "Ajouter les noms depuis le répertoire" else "$n choisi${if (n > 1) "s" else ""}, ${vm.contacts.count { it.choisi && it.envoye }} déjà servi(s)", color = Doux, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Doux)
        }
        vm.cartes.forEachIndexed { i, k ->
            Spacer(Modifier.height(22.dp))
            Miniature(vm, k, null, 720, Modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(14.dp)).clickable { vm.ouvrir(i) })
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k.nom, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                FilledTonalButton({ vm.ouvrir(i) }) { Text("Modifier") }
                Spacer(Modifier.width(8.dp))
                Button({ vm.active = i; vm.ecran = Ecran.Contacts }) { Text("Envoyer") }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
    if (apropos) AlertDialog({ apropos = false }, { TextButton({ apropos = false }) { Text("Fermer") } },
        icon = { Image(painterResource(R.drawable.logo), null, Modifier.size(84.dp)) },
        title = { Text("Merom Wish 1.1", textAlign = TextAlign.Center) },
        text = { Text("Des cartes de vœux au nom de chacun.\n\nConçue par Franck Salem.\n\nTes photos et tes contacts restent sur ton téléphone. Une carte ne part que lorsque tu appuies sur Envoyer dans WhatsApp.") })
}

// ---------- Couleurs ----------
val PALETTE = listOf(0xFFFFFFFF, 0xFF000000, 0xFF17171A, 0xFFFFC04D, 0xFFFFA100, 0xFFD9B45B, 0xFFFF6B6B, 0xFFE0115F, 0xFFC4101F, 0xFF4A0008,
    0xFFB25CE0, 0xFF3D1A78, 0xFF14163A, 0xFF124A80, 0xFF3B9AD0, 0xFFC9D4EF, 0xFF0E8F7E, 0xFF1F7A45, 0xFFB8E04A, 0xFFFFE9BE).map { it.toInt() }

@Composable
fun Couleurs(titre: String, valeur: Int, aucune: Boolean = false, change: (Int) -> Unit) {
    var perso by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(titre, color = Doux, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip({ perso = true }, { Text("Autre") }, leadingIcon = { Icon(Icons.Filled.Palette, null, Modifier.size(18.dp)) })
            if (aucune) FilterChip(valeur == 0, { change(0) }, { Text("Aucune") })
            PALETTE.forEach { c ->
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c)).border(if (c == valeur) 3.dp else 1.dp, if (c == valeur) Or else Color(0x66FFFFFF), CircleShape).clickable { change(c) })
            }
        }
    }
    if (perso) {
        val dep = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(if (valeur == 0) 0xFFFFC04D.toInt() else valeur, it) } }
        var t by remember { mutableFloatStateOf(dep[0]) }; var s by remember { mutableFloatStateOf(dep[1]) }; var v by remember { mutableFloatStateOf(dep[2]) }
        var a by remember { mutableFloatStateOf(if (valeur == 0) 1f else (valeur ushr 24) / 255f) }
        val c = android.graphics.Color.HSVToColor((a * 255).toInt(), floatArrayOf(t, s, v))
        AlertDialog({ perso = false }, { TextButton({ change(c); perso = false }) { Text("Appliquer") } }, dismissButton = { TextButton({ perso = false }) { Text("Annuler") } },
            title = { Text("Choisir une couleur") }, text = {
                Column {
                    Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(c)).border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(12.dp)))
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360, 1f, 1f) })))
                    Text("Teinte"); Slider(t, { t = it }, valueRange = 0f..359f)
                    Text("Intensité"); Slider(s, { s = it })
                    Text("Clarté"); Slider(v, { v = it })
                    Text("Opacité"); Slider(a, { a = it }, valueRange = .05f..1f)
                }
            })
    }
}
