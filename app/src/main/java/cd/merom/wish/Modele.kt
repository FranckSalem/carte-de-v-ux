package cd.merom.wish

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.UUID

/** Un élément posé sur la carte. x et y désignent son centre ; tout est en pixels de la carte. */
@Serializable
data class Calque(
    val id: String = UUID.randomUUID().toString(),
    val type: String,                 // "texte", "image", "decor"
    val titre: String,                // nom affiché dans l'éditeur
    val x: Float, val y: Float,
    val w: Float, val h: Float = 0f,  // pour un texte : h = hauteur maximale (0 = libre)
    val rot: Float = 0f,
    val couleur: Int = -1,
    val couleur2: Int = 0,            // 0 = pas de dégradé
    val visible: Boolean = true,
    // texte
    val texte: String = "",
    val police: String = "montserrat",
    val taille: Float = 40f,
    val align: String = "gauche",
    val interligne: Float = 1.1f,
    val espace: Float = 0f,
    val ombre: Boolean = false,
    // image
    val fichier: String = "",
    val original: String = "",
    val role: String = "",            // "photo", "logo", "signature"
    val remplir: Boolean = false,     // vrai = l'image remplit le cadre
    val masque: String = "rect",      // "rect", "arrondi", "cercle"
    // recadrage : parts cachées de l'image à gauche, en haut, à droite et en bas (de 0 à 1)
    val cadre: Boolean = false,       // vrai = le cadre épouse exactement la partie visible
    val rg: Float = 0f, val rh: Float = 0f, val rd: Float = 0f, val rb: Float = 0f,
    val etirer: Boolean = false,      // vrai = les bords déforment l'image au lieu de la rogner
    val contour: Float = 0f,          // épaisseur de la bordure
    val teinte: Int = 0,              // couleur d'encre d'une signature (0 = couleur d'origine)
    // décor
    val forme: String = "",
)

@Serializable
data class Carte(
    val modele: Int,
    val nom: String,
    val w: Int, val h: Int,
    val fond: String,                 // "nuit", "duo", "hiver", "degrade", "fete", "uni"
    val c1: Int, val c2: Int,
    val fondImage: String = "",
    val voile: Float = 0.35f,
    val calques: List<Calque>,
)

@Serializable
data class Destinataire(
    val cle: String,                  // numéro international, sans +
    val nomContact: String,
    val nomCarte: String,             // nom modifiable, écrit sur la carte
    val nomModifie: Boolean = false,
    val whatsapp: Boolean = false,
    val manuel: Boolean = false,
    val choisi: Boolean = false,
    val envoye: Boolean = false,
)

fun hex(v: Long): Int = v.toInt()

/** De juillet à décembre on souhaite déjà l'année suivante. */
fun anneeVoeux(): Int = Calendar.getInstance().let {
    it.get(Calendar.YEAR) + if (it.get(Calendar.MONTH) >= Calendar.JULY) 1 else 0
}

object Modeles {
    fun tous() = listOf(un(), deux(), trois())
    fun neuf(n: Int) = tous()[n - 1]

    private fun t(titre: String, texte: String, x: Float, y: Float, w: Float, taille: Float, police: String,
                  couleur: Long = 0xFFFFFFFF, couleur2: Long = 0, h: Float = 0f, align: String = "gauche",
                  rot: Float = 0f, inter: Float = 1.1f, espace: Float = 0f, ombre: Boolean = false) =
        Calque(type = "texte", titre = titre, texte = texte, x = x, y = y, w = w, h = h, taille = taille, police = police,
            couleur = hex(couleur), couleur2 = hex(couleur2), align = align, rot = rot, interligne = inter, espace = espace, ombre = ombre)

    private fun d(titre: String, forme: String, x: Float, y: Float, w: Float, h: Float, c: Long, c2: Long = 0, rot: Float = 0f) =
        Calque(type = "decor", titre = titre, forme = forme, x = x, y = y, w = w, h = h, couleur = hex(c), couleur2 = hex(c2), rot = rot)

    private fun img(titre: String, role: String, x: Float, y: Float, w: Float, h: Float) =
        Calque(type = "image", titre = titre, role = role, x = x, y = y, w = w, h = h)

    private fun un() = Carte(1, "Nuit créative", 1080, 1350, "nuit", hex(0xFF08080B), hex(0xFF34343F), calques = listOf(
        d("Barre d'icônes", "icones", 100f, 640f, 66f, 1060f, 0xFF2B2B33, 0xFFF2F2F5),
        img("Logo", "logo", 560f, 118f, 110f, 110f),
        t("Mon nom", "Franck Salem", 810f, 100f, 350f, 42f, "montserrat_gras", 0xFFFF9A1F, 0xFFFF2D6B, h = 60f),
        t("Téléphone", "+243 000 000 000", 810f, 148f, 350f, 28f, "montserrat", h = 40f),
        t("Titre 1", "Bonne", 560f, 400f, 740f, 190f, "fredoka", h = 240f),
        t("Titre 2", "Année", 590f, 590f, 800f, 250f, "fredoka", 0xFFFFA100, 0xFFE0115F, h = 310f),
        t("Année", anneeVoeux().toString(), 420f, 775f, 460f, 130f, "fredoka", h = 170f),
        d("Trait sous l'année", "trait", 350f, 862f, 310f, 26f, 0xFFFFA100, 0xFFE0115F),
        d("Stylo", "stylo", 175f, 940f, 520f, 74f, 0xFF3A3A42, 0xFFB9B9C4, rot = -22f),
        d("Encadré", "verre", 745f, 1035f, 560f, 330f, 0xFFFFFFFF),
        t("Destinataire", "Pour {nom}", 745f, 935f, 480f, 48f, "montserrat_gras", align = "centre", h = 70f),
        d("Trait de l'encadré", "trait", 745f, 985f, 240f, 16f, 0xFFFFA100, 0xFFE0115F),
        t("Message", "Que cette nouvelle année t'apporte la santé, la paix et la réussite dans tout ce que tu entreprendras.",
            745f, 1088f, 480f, 30f, "montserrat", align = "centre", h = 180f, inter = 1.2f),
        img("Signature", "signature", 320f, 1140f, 230f, 130f),
        t("Bas de page", "Avec toute mon amitié", 745f, 1265f, 560f, 44f, "dancing", 0xFFFFC46B, align = "centre", h = 70f),
    ))

    private fun deux() = Carte(2, "Prestige rouge", 1080, 1080, "duo", hex(0xFF17171A), hex(0xFFF7F5F2), calques = listOf(
        t("Année en filigrane", anneeVoeux().toString(), 52f, 540f, 1080f, 250f, "unbounded", 0x1CFFFFFF, align = "centre", rot = -90f),
        d("Branche de sapin", "sapin", 985f, 150f, 420f, 420f, 0xFF1F7A45, 0xFF0E4D2A, rot = 20f),
        d("Baies rouges", "baies", 1000f, 300f, 120f, 120f, 0xFFD3122A),
        d("Flocon", "flocon", 860f, 60f, 90f, 90f, 0xFFD9B45B),
        img("Logo 1", "logo", 180f, 120f, 100f, 100f),
        img("Logo 2", "logo", 300f, 120f, 100f, 100f),
        t("Organisation", "Votre organisation", 505f, 120f, 280f, 27f, "montserrat_gras", h = 80f),
        d("Ligne verticale", "rect", 104f, 520f, 3f, 600f, 0xCCFFFFFF),
        t("Destinataire", "Pour {nom}", 345f, 255f, 430f, 38f, "montserrat_gras", 0xFFFFE9BE, h = 60f),
        t("Message", "Une page se tourne, une autre s'ouvre. Que l'année qui commence soit celle des projets réalisés, des liens renforcés et des cœurs en paix.\n\nMerci de faire partie du chemin.",
            345f, 445f, 430f, 28f, "montserrat", h = 340f, inter = 1.2f),
        t("Titre", "BONNE\nANNÉE", 350f, 700f, 440f, 74f, "unbounded", 0xFFFFE3A8, 0xFFFFFFFF, h = 200f, inter = 1.0f),
        img("Photo", "photo", 800f, 610f, 560f, 940f),
        d("Bandeau", "bandeau", 570f, 960f, 1020f, 140f, 0xFF4A0008, 0xFFC4101F),
        t("Réseaux sociaux", "WhatsApp : +243 000 000 000\nFacebook : votre page", 330f, 960f, 420f, 24f, "montserrat", h = 90f, inter = 1.25f),
        t("Mon nom", "FRANCK SALEM", 820f, 960f, 420f, 34f, "unbounded", h = 100f),
        img("Signature", "signature", 240f, 838f, 210f, 80f),
    ))

    private fun trois() = Carte(3, "Hiver bleu", 1080, 1080, "hiver", hex(0xFFF6F7FD), hex(0xFFC9D4EF), calques = listOf(
        d("Cadeau", "cadeau", 960f, 110f, 330f, 300f, 0xFF1F66A8, 0xFFEAF2FB, rot = 14f),
        d("Étoile floue", "etoile_floue", 60f, 360f, 210f, 210f, 0xFF6FA6DC),
        d("Étoile dorée", "etoile", 900f, 420f, 210f, 210f, 0xFFF3C64B, 0xFFC98F12, rot = 12f),
        img("Logo", "logo", 440f, 165f, 170f, 130f),
        t("Titre 1", "Heureuse", 400f, 305f, 480f, 84f, "pacifico", 0xFF1D5E97, h = 170f, align = "centre", rot = -4f),
        t("Titre 2", "Année", 400f, 450f, 520f, 190f, "lilita", 0xFF3B9AD0, 0xFF124A80, h = 240f, align = "centre"),
        d("Étiquette", "etiquette", 430f, 565f, 210f, 74f, 0xFFD8182B, 0xFFFFFFFF, rot = -6f),
        t("Année", anneeVoeux().toString(), 444f, 565f, 150f, 46f, "montserrat_gras", align = "centre", rot = -6f, h = 70f),
        t("Destinataire", "Pour {nom}", 365f, 645f, 410f, 40f, "montserrat_gras", 0xFF124A80, h = 60f),
        t("Message", "Nouvelle année, nouveau départ ! Que le Seigneur te comble de ses bienfaits et veille sur toute ta maison.",
            365f, 768f, 410f, 29f, "montserrat", 0xFF33363F, h = 180f, inter = 1.15f),
        t("Vœux de", "VŒUX DE", 365f, 880f, 410f, 22f, "montserrat", 0xFFD8182B, espace = 0.3f, h = 40f),
        t("Mon nom", "Franck Salem", 365f, 922f, 410f, 42f, "montserrat_gras", 0xFF124A80, h = 60f),
        img("Signature", "signature", 270f, 1005f, 220f, 90f),
        img("Photo", "photo", 800f, 680f, 540f, 800f),
        d("Étoile bleue", "etoile_floue", 520f, 1060f, 220f, 220f, 0xFF2C5FC0, rot = 10f),
    ))
}
