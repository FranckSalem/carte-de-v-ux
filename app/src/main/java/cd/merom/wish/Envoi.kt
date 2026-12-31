package cd.merom.wish

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EcranContacts(vm: App) {
    val ctx = LocalContext.current
    var recherche by remember { mutableStateOf("") }
    var filtre by remember { mutableStateOf("tous") }
    var modif by remember { mutableStateOf<Destinataire?>(null) }
    var ajout by remember { mutableStateOf(false) }
    var reglages by remember { mutableStateOf(false) }
    var permis by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permis = it; if (it) vm.lireRepertoire() else vm.dire("Autorise l'accès aux contacts dans les réglages du téléphone, ou ajoute les noms à la main.")
    }
    LaunchedEffect(Unit) { if (permis) vm.lireRepertoire() }
    val liste = remember(vm.contacts, recherche, filtre) {
        vm.contacts.filter {
            (recherche.isBlank() || it.nomCarte.contains(recherche.trim(), true) || it.nomContact.contains(recherche.trim(), true) || it.cle.contains(recherche.filter(Char::isDigit).ifEmpty { "?" })) &&
                when (filtre) { "whatsapp" -> it.whatsapp; "choisis" -> it.choisi; else -> true }
        }
    }
    val n = vm.contacts.count { it.choisi }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Barre("Destinataires", { vm.ecran = Ecran.Accueil }) {
            IconButton({ ajout = true }) { Icon(Icons.Filled.PersonAdd, "Ajouter une personne") }
            IconButton({ reglages = true }) { Icon(Icons.Filled.Settings, "Réglages d'envoi") }
        }
        if (vm.contacts.isNotEmpty() || permis) {
            OutlinedTextField(recherche, { recherche = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Chercher un nom ou un numéro") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
            Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("tous" to "Tous", "whatsapp" to "WhatsApp", "choisis" to "Choisis ($n)").forEach { (f, t) -> FilterChip(filtre == f, { filtre = f }, { Text(t) }) }
                val cles = liste.map { it.cle }.toSet(); val tout = liste.isNotEmpty() && liste.all { it.choisi }
                TextButton({ vm.majContacts(vm.contacts.map { if (it.cle in cles) it.copy(choisi = !tout) else it }) }) { Text(if (tout) "Tout décocher" else "Tout cocher") }
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            if (!permis) item {
                Column(Modifier.padding(16.dp).clip(RoundedCornerShape(18.dp)).background(Panneau).padding(20.dp)) {
                    Text("Ajoute les noms depuis ton répertoire", style = MaterialTheme.typography.titleLarge)
                    Text("Merom Wish lit les noms et les numéros pour écrire chaque carte. Rien ne quitte ton téléphone.", color = Doux, modifier = Modifier.padding(vertical = 10.dp))
                    GrosBouton("Utiliser mes contacts", Icons.Filled.Contacts) { demande.launch(Manifest.permission.READ_CONTACTS) }
                }
            }
            if (liste.isEmpty() && permis && vm.occupe == null) item { Text(if (vm.contacts.isEmpty()) "Ton répertoire est vide. Ajoute une personne avec le bouton en haut." else "Personne ne correspond.", Modifier.fillMaxWidth().padding(32.dp), color = Doux, textAlign = TextAlign.Center) }
            items(liste, { it.cle }) { d ->
                Row(Modifier.fillMaxWidth().clickable { vm.majContact(d.cle) { it.copy(choisi = !it.choisi) } }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(d.choisi, null, Modifier.padding(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.nomCarte, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (d.nomModifie && d.nomContact != d.nomCarte) "${d.nomContact}, " else "") + "+${d.cle}", color = Doux, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (d.envoye) Icon(Icons.Filled.CheckCircle, "Déjà envoyée", tint = Vert)
                    IconButton({ modif = d }) { Icon(Icons.Filled.Edit, "Modifier le nom de ${d.nomCarte}", tint = Or) }
                }
            }
        }
        Surface(color = Panneau) {
            Column(Modifier.padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    vm.cartes.forEachIndexed { i, k ->
                        Miniature(vm, k, null, 160, Modifier.height(64.dp).border(3.dp, if (vm.active == i) Or else Color.Transparent, RoundedCornerShape(14.dp)).clickable { vm.active = i; vm.annuler.clear(); vm.choisi = null })
                    }
                    Text("Carte à envoyer : ${vm.carte.nom}", color = Doux, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                GrosBouton(if (n == 0) "Coche au moins une personne" else "Vérifier les noms ($n)", Icons.Filled.Edit, Modifier.fillMaxWidth(), n > 0) { vm.ecran = Ecran.Noms }
            }
        }
    }
    modif?.let { d -> DialogueNom(vm, d) { modif = null } }
    if (ajout) {
        var nom by remember { mutableStateOf("") }; var num by remember { mutableStateOf("") }
        val cle = vm.d.numero(num)
        AlertDialog({ ajout = false }, { TextButton({
            vm.majContacts((vm.contacts.filter { it.cle != cle } + Destinataire(cle, nom.trim(), nom.trim(), true, manuel = true, choisi = true)).sortedBy { it.nomCarte.lowercase() }); ajout = false
        }, enabled = nom.isNotBlank() && cle.length >= 8) { Text("Ajouter") } }, dismissButton = { TextButton({ ajout = false }) { Text("Annuler") } }, title = { Text("Ajouter une personne") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nom, { nom = it }, label = { Text("Nom sur la carte") }, singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words))
                OutlinedTextField(num, { num = it }, label = { Text("Numéro WhatsApp") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), supportingText = { if (cle.length >= 8) Text("+$cle") })
            }
        })
    }
    if (reglages) {
        var leg by remember { mutableStateOf(vm.d.legende) }; var ind by remember { mutableStateOf(vm.d.indicatif) }; var app by remember { mutableStateOf(vm.d.appli) }
        AlertDialog({ reglages = false }, { TextButton({
            vm.d.legende = leg; vm.d.appli = app; val change = ind != vm.d.indicatif; if (ind.isNotBlank()) vm.d.indicatif = ind
            reglages = false; if (change && permis) vm.lireRepertoire()
        }) { Text("Enregistrer") } }, dismissButton = { TextButton({ reglages = false }) { Text("Annuler") } }, title = { Text("Réglages d'envoi") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(leg, { leg = it }, label = { Text("Message envoyé avec la carte") }, supportingText = { Text("{nom} devient le nom de la personne.") })
                OutlinedTextField(ind, { ind = it.filter(Char::isDigit) }, label = { Text("Indicatif du pays") }, prefix = { Text("+") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), supportingText = { Text("Ajouté aux numéros qui commencent par 0.") })
                val apps = vm.d.installees()
                if (apps.size > 1) apps.forEach { (p, t) -> Row(Modifier.fillMaxWidth().clickable { app = p }, verticalAlignment = Alignment.CenterVertically) { RadioButton(app == p, { app = p }); Text(t) } }
                if (vm.contacts.any { it.envoye }) OutlinedButton({ vm.majContacts(vm.contacts.map { it.copy(envoye = false) }); vm.dire("Les coches vertes sont effacées.") }) { Text("Oublier les envois déjà faits") }
            }
        })
    }
}

/** Dernière vérification : tous les noms choisis, chacun modifiable, avant de préparer les cartes. */
@Composable
fun EcranNoms(vm: App) {
    val file = vm.contacts.filter { it.choisi }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Barre("Noms sur les cartes", { vm.ecran = Ecran.Contacts })
        Text("Corrige les noms comme tu veux les voir écrits. Ton répertoire ne change pas.", color = Doux, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(file, { it.cle }) { d ->
                ChampNom(vm, d, if (d.nomContact != d.nomCarte && !d.manuel) "Dans ton répertoire : ${d.nomContact}" else "+${d.cle}")
            }
        }
        Surface(color = Panneau) {
            GrosBouton("Continuer vers l'envoi", Icons.AutoMirrored.Filled.Send, Modifier.fillMaxWidth().padding(14.dp), file.isNotEmpty() && file.none { it.nomCarte.isBlank() }) { vm.ecran = Ecran.Envoi }
        }
    }
}

@Composable
private fun ChampNom(vm: App, d: Destinataire, aide: String) {
    var nom by remember(d.cle) { mutableStateOf(d.nomCarte) }
    OutlinedTextField(nom, { nom = it; vm.majContact(d.cle) { x -> x.copy(nomCarte = it, nomModifie = true) } }, Modifier.fillMaxWidth(),
        label = { Text("Nom sur la carte") }, singleLine = true, isError = nom.isBlank(), shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words),
        supportingText = { Text(if (nom.isBlank()) "Écris un nom" else aide, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { if (nom.isNotEmpty()) IconButton({ nom = ""; vm.majContact(d.cle) { it.copy(nomCarte = "", nomModifie = true) } }) { Icon(Icons.Filled.Close, "Effacer le nom") } else Icon(Icons.Filled.Edit, null) })
}

@Composable
fun DialogueNom(vm: App, d: Destinataire, fermer: () -> Unit) {
    var nom by remember { mutableStateOf(d.nomCarte) }
    AlertDialog(fermer, { TextButton({ vm.majContact(d.cle) { it.copy(nomCarte = nom.trim(), nomModifie = true) }; fermer() }, enabled = nom.isNotBlank()) { Text("Enregistrer") } },
        dismissButton = { TextButton(fermer) { Text("Annuler") } }, title = { Text("Nom sur la carte") }, text = {
            Column {
                OutlinedTextField(nom, { nom = it }, singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words), label = { Text("Exemple : Maman Marie") })
                Text("Ton répertoire ne change pas : seul le nom écrit sur la carte est modifié.", color = Doux, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                if (d.manuel) TextButton({ vm.majContacts(vm.contacts.filter { it.cle != d.cle }); fermer() }) { Text("Retirer cette personne", color = Corail) }
                else if (nom != d.nomContact) TextButton({ nom = d.nomContact }) { Text("Reprendre « ${d.nomContact} »") }
            }
        })
}

@Composable
fun EcranEnvoi(vm: App) {
    val ctx = LocalContext.current
    val file = vm.contacts.filter { it.choisi }
    var cle by remember { mutableStateOf(file.firstOrNull { !it.envoye }?.cle) }
    var parti by remember { mutableStateOf<String?>(null) }      // WhatsApp vient d'être ouvert pour cette personne
    var confirmer by remember { mutableStateOf(false) }
    val d = file.find { it.cle == cle }
    val servis = file.count { it.envoye }
    fun suivant() { val i = file.indexOfFirst { it.cle == cle }; cle = (file.drop(i + 1) + file.take(i + 1)).firstOrNull { !it.envoye && it.cle != cle }?.cle ?: file.find { it.cle == cle && !it.envoye }?.cle }
    LifecycleResumeEffect(Unit) { if (parti != null) confirmer = true; onPauseOrDispose { } }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Barre("Envoyer sur WhatsApp", { vm.ecran = Ecran.Noms })
        LinearProgressIndicator({ if (file.isEmpty()) 0f else servis / file.size.toFloat() }, Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(8.dp).clip(RoundedCornerShape(4.dp)), color = Vert, trackColor = Panneau2)
        Text("$servis envoyée${if (servis > 1) "s" else ""} sur ${file.size}", color = Doux, modifier = Modifier.padding(8.dp))
        if (d == null) {
            Column(Modifier.weight(1f).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Celebration, null, Modifier.size(84.dp), tint = Or)
                Text("Toutes les cartes sont parties !", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                GrosBouton("Retour à l'accueil", Icons.Filled.Home) { vm.ecran = Ecran.Accueil }
            }
        } else {
            Box(Modifier.padding(horizontal = 18.dp)) { ChampNom(vm, d, "+${d.cle}") }
            Box(Modifier.weight(1f).padding(14.dp), Alignment.Center) { Miniature(vm, vm.carte, d.nomCarte, 900, editeur = false) }
            Column(Modifier.padding(horizontal = 18.dp)) {
                GrosBouton("Ouvrir WhatsApp", Icons.AutoMirrored.Filled.Send, Modifier.fillMaxWidth(), d.nomCarte.isNotBlank(), Vert) {
                    vm.travail("Préparation de la carte…") {
                        val i = withContext(Dispatchers.IO) { vm.d.versWhatsApp(vm.carte, d) }
                        if (i == null) vm.dire("WhatsApp n'est pas installé sur ce téléphone. Utilise « Autre application ».")
                        else { ctx.startActivity(i); parti = d.cle }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton({ vm.travail("Préparation…") { val i = withContext(Dispatchers.IO) { vm.d.partager(vm.carte, d.nomCarte) }; ctx.startActivity(i); parti = d.cle } }) { Text("Autre application") }
                    TextButton({ suivant() }, enabled = file.count { !it.envoye } > 1) { Text("Passer") }
                }
            }
        }
    }
    if (confirmer) {
        val p = file.find { it.cle == parti }
        if (p == null) { confirmer = false; parti = null } else AlertDialog({ }, { Button({
            suivant(); vm.majContact(p.cle) { it.copy(envoye = true) }; if (cle == p.cle) cle = null
            parti = null; confirmer = false
        }) { Text("Oui, personne suivante") } }, dismissButton = { TextButton({ parti = null; confirmer = false }) { Text("Pas encore") } },
            title = { Text("Carte envoyée à ${p.nomCarte} ?") })
    }
}
