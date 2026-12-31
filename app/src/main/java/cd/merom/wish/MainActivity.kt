package cd.merom.wish

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Or = Color(0xFFFFC04D)
val Corail = Color(0xFFFF6B6B)
val Nuit = Color(0xFF14163A)
val Panneau = Color(0xFF20245A)
val Panneau2 = Color(0xFF2C3173)
val Doux = Color(0xFFB9C0E8)
val Vert = Color(0xFF39C27A)
val Degrade = Brush.linearGradient(listOf(Color(0xFF1B5A8C), Color(0xFF1E2A66), Color(0xFF241150)))
val Titre = FontFamily(Font(R.font.fredoka))
val Corps = FontFamily(Font(R.font.montserrat, FontWeight.Normal), Font(R.font.montserrat_gras, FontWeight.Bold))

enum class Ecran { Lancement, Accueil, Editeur, Contacts, Noms, Envoi }

class App(app: Application) : AndroidViewModel(app) {
    val d = Donnees(app)
    var ecran by mutableStateOf(Ecran.Lancement)
    val cartes = mutableStateListOf<Carte>()
    var active by mutableIntStateOf(0)
    var contacts by mutableStateOf<List<Destinataire>>(emptyList())
    var choisi by mutableStateOf<String?>(null)
    var occupe by mutableStateOf<String?>(null)
    val annuler = mutableStateListOf<Carte>()
    private var sauvegarde: Job? = null

    init {
        cartes.addAll((1..3).map(d::carte))
        contacts = d.contacts()
        viewModelScope.launch(Dispatchers.IO) { d.menage(cartes.toList()) }
    }

    val carte get() = cartes[active]

    fun ouvrir(i: Int) { active = i; annuler.clear(); choisi = null; ecran = Ecran.Editeur }

    fun memoriser() { if (annuler.lastOrNull() != carte) annuler.add(carte); if (annuler.size > 40) annuler.removeAt(0) }

    /** histo = faux pendant un glissement : l'état de départ a déjà été mémorisé. */
    fun changer(histo: Boolean = true, f: (Carte) -> Carte) {
        if (histo) memoriser()
        cartes[active] = f(carte)
        sauver()
    }

    fun revenir() { annuler.removeLastOrNull()?.let { cartes[active] = it; if (it.calques.none { c -> c.id == choisi }) choisi = null; sauver() } }

    fun modifier(id: String, histo: Boolean = true, f: (Calque) -> Calque) =
        changer(histo) { k -> k.copy(calques = k.calques.map { if (it.id == id) f(it) else it }) }

    fun ajouter(c: Calque) { changer { it.copy(calques = it.calques + c) }; choisi = c.id }

    private fun sauver() {
        sauvegarde?.cancel()
        val k = carte
        sauvegarde = viewModelScope.launch { delay(350); withContext(Dispatchers.IO) { d.garder(k) } }
    }

    fun sauverMaintenant() { sauvegarde?.cancel(); d.garder(carte) }

    fun majContacts(l: List<Destinataire>) { contacts = l; viewModelScope.launch(Dispatchers.IO) { synchronized(d) { d.garderContacts(contacts) } } }
    fun majContact(cle: String, f: (Destinataire) -> Destinataire) = majContacts(contacts.map { if (it.cle == cle) f(it) else it })

    fun lireRepertoire() = travail("Lecture du répertoire…") {
        val l = withContext(Dispatchers.IO) { d.lireRepertoire(contacts) }
        // garde les modifications faites pendant la lecture
        val vifs = contacts.associateBy { it.cle }
        majContacts(l.map { n -> vifs[n.cle]?.let { n.copy(choisi = it.choisi, envoye = it.envoye, nomModifie = it.nomModifie, nomCarte = if (it.nomModifie) it.nomCarte else n.nomCarte) } ?: n })
    }

    fun travail(message: String, f: suspend () -> Unit) {
        if (occupe != null) return
        occupe = message
        viewModelScope.launch {
            try { f() } catch (e: Exception) { dire("Désolé, ça n'a pas marché : ${e.localizedMessage ?: "erreur"}") } finally { occupe = null }
        }
    }

    fun dire(m: String) = Toast.makeText(getApplication(), m, Toast.LENGTH_LONG).show()

    fun supprimer(id: String) { choisi = null; changer { k -> k.copy(calques = k.calques.filter { it.id != id }) } }

    fun importer(uri: Uri, detourer: Boolean, role: String, fin: (String, String) -> Unit) =
        travail(if (detourer) "Je découpe l'image…" else "Ajout de l'image…") {
            val orig = withContext(Dispatchers.IO) { d.importer(uri) }
            val net = if (detourer) withContext(Dispatchers.Default) { runCatching { d.decouper(role, orig) }.getOrNull() } else null
            if (detourer && net == null) dire(if (role == "signature") "Je n'ai pas pu séparer la signature du papier : je l'ajoute telle quelle." else "Je n'ai pas trouvé de personne sur cette photo : je l'ajoute telle quelle.")
            fin(net ?: orig, orig)
        }

    suspend fun rendu(k: Carte, largeur: Int, nom: String?, editeur: Boolean): Bitmap =
        withContext(Dispatchers.Default) { Rendu.bitmap(getApplication(), k, largeur, nom, editeur) }

    override fun onCleared() { d.garder(carte) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sombre = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(sombre, sombre)
        setContent {
            val base = Typography()
            fun TextStyle.c() = copy(fontFamily = Corps)
            MaterialTheme(
                colorScheme = darkColorScheme(primary = Or, onPrimary = Nuit, secondary = Corail, background = Nuit, surface = Panneau,
                    onSurface = Color.White, onBackground = Color.White, surfaceVariant = Panneau2, onSurfaceVariant = Doux,
                    surfaceContainerHigh = Panneau, surfaceContainer = Panneau, surfaceContainerHighest = Panneau2,
                    secondaryContainer = Panneau2, onSecondaryContainer = Color.White, outline = Color(0xFF6E76B5)),
                typography = base.copy(bodyLarge = base.bodyLarge.c(), bodyMedium = base.bodyMedium.c(), bodySmall = base.bodySmall.c(),
                    labelLarge = base.labelLarge.c(), labelMedium = base.labelMedium.c(), labelSmall = base.labelSmall.c(),
                    titleLarge = base.titleLarge.copy(fontFamily = Titre), titleMedium = base.titleMedium.c(), headlineSmall = base.headlineSmall.copy(fontFamily = Titre)),
            ) {
                val vm: App = viewModel()
                Box(Modifier.fillMaxSize().background(Degrade)) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        AnimatedContent(vm.ecran, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, label = "ecran") { e ->
                            when (e) {
                                Ecran.Lancement -> EcranLancement { vm.ecran = Ecran.Accueil }
                                Ecran.Accueil -> EcranAccueil(vm)
                                Ecran.Editeur -> EcranEditeur(vm)
                                Ecran.Contacts -> EcranContacts(vm)
                                Ecran.Noms -> EcranNoms(vm)
                                Ecran.Envoi -> EcranEnvoi(vm)
                            }
                        }
                    }
                    vm.occupe?.let { Attente(it) }
                }
                BackHandler(vm.ecran != Ecran.Accueil && vm.ecran != Ecran.Lancement) {
                    if (vm.ecran == Ecran.Editeur && vm.choisi != null) vm.choisi = null
                    else vm.ecran = when (vm.ecran) { Ecran.Envoi -> Ecran.Noms; Ecran.Noms -> Ecran.Contacts; else -> Ecran.Accueil }
                }
            }
        }
    }
}
