package cd.merom.wish

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.max

class Donnees(private val ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val prefs = ctx.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    var indicatif: String
        get() = prefs.getString("indicatif", "243")!!
        set(v) = prefs.edit().putString("indicatif", v.filter(Char::isDigit)).apply()
    var legende: String
        get() = prefs.getString("legende", "Bonne et heureuse année ${anneeVoeux()}, {nom} ! 🎉")!!
        set(v) = prefs.edit().putString("legende", v).apply()
    var appli: String
        get() = prefs.getString("appli", "com.whatsapp")!!
        set(v) = prefs.edit().putString("appli", v).apply()

    private fun ecrire(f: File, t: String) { val tmp = File(f.path + ".tmp"); tmp.writeText(t); tmp.renameTo(f) }

    fun carte(n: Int): Carte = runCatching { json.decodeFromString<Carte>(File(ctx.filesDir, "carte_$n.json").readText()) }.getOrElse { Modeles.neuf(n) }
    fun garder(c: Carte) = ecrire(File(ctx.filesDir, "carte_${c.modele}.json"), json.encodeToString(c))
    fun contacts(): List<Destinataire> = runCatching { json.decodeFromString<List<Destinataire>>(File(ctx.filesDir, "contacts.json").readText()) }.getOrElse { emptyList() }
    fun garderContacts(l: List<Destinataire>) = ecrire(File(ctx.filesDir, "contacts.json"), json.encodeToString(l))

    fun numero(brut: String): String {
        val plus = brut.trim().startsWith("+")
        val n = brut.filter(Char::isDigit)
        return when {
            plus -> n
            n.startsWith("00") -> n.drop(2)
            n.startsWith("0") -> indicatif + n.drop(1)
            n.length == 9 && indicatif == "243" -> "243$n"
            else -> n
        }
    }

    /** Relit le répertoire du téléphone sans écraser les noms modifiés, les choix ni les envois. */
    fun lireRepertoire(anciens: List<Destinataire>): List<Destinataire> {
        val surWhatsApp = HashSet<String>()
        val trouves = LinkedHashMap<String, String>()
        ctx.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.DATA1),
            "${ContactsContract.Data.MIMETYPE} IN (?,?)",
            arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.profile", "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"), null)?.use {
            while (it.moveToNext()) it.getString(0)?.substringBefore('@')?.filter(Char::isDigit)?.let(surWhatsApp::add)
        }
        val tel = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        ctx.contentResolver.query(tel, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use {
            while (it.moveToNext()) {
                val num = numero(it.getString(1) ?: continue)
                if (num.length >= 8) trouves.putIfAbsent(num, it.getString(0) ?: num)
            }
        }
        val parCle = anciens.associateBy { it.cle }
        val lus = trouves.map { (num, nom) ->
            val a = parCle[num]
            if (a == null) Destinataire(num, nom, nom, whatsapp = num in surWhatsApp)
            else a.copy(nomContact = nom, nomCarte = if (a.nomModifie) a.nomCarte else nom, whatsapp = num in surWhatsApp)
        }
        return (lus + anciens.filter { it.manuel && it.cle !in trouves }).sortedBy { it.nomCarte.lowercase() }
    }

    // ---------- Images ----------
    private fun nouveau() = File(File(ctx.filesDir, "images").apply { mkdirs() }, UUID.randomUUID().toString() + ".png")

    fun enregistrer(b: Bitmap): String = nouveau().also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path

    fun importer(uri: Uri): String {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (max(o.outWidth, o.outHeight) / (s * 2) >= 1400) s *= 2
        val brut = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            ?: error("image illisible")
        val angle = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees } }.getOrDefault(0)
        val e = minOf(1f, 1600f / max(brut.width, brut.height))
        val b = Bitmap.createBitmap(brut, 0, 0, brut.width, brut.height, Matrix().apply { postScale(e, e); postRotate(angle.toFloat()) }, true)
        return enregistrer(b)
    }

    /** Détoure la personne, entièrement sur le téléphone (aucune photo n'est envoyée sur Internet). */
    fun enleverFond(chemin: String): String? {
        val src = BitmapFactory.decodeFile(chemin)?.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        val outil = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        val m = try { Tasks.await(outil.process(InputImage.fromBitmap(src, 0))) } finally { outil.close() }
        val w = src.width; val h = src.height
        val t = m.buffer.apply { rewind() }.asFloatBuffer()
        val mw = m.width; val mh = m.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        var g = w; var d = -1; var ht = h; var bs = -1
        for (y in 0 until h) for (x in 0 until w) {
            val conf = t.get((y * mh / h) * mw + x * mw / w)
            val k = ((conf - .35f) / .45f).coerceIn(0f, 1f)
            val a = (k * k * (3 - 2 * k) * (px[y * w + x] ushr 24)).toInt()
            px[y * w + x] = (px[y * w + x] and 0xFFFFFF) or (a shl 24)
            if (a > 128) { if (x < g) g = x; if (x > d) d = x; if (y < ht) ht = y; if (y > bs) bs = y }
        }
        if (d - g < w / 12 || bs - ht < h / 12) return null   // personne trouvée
        src.setHasAlpha(true); src.setPixels(px, 0, w, 0, 0, w, h)
        return enregistrer(Bitmap.createBitmap(src, g, ht, d - g + 1, bs - ht + 1))
    }

    /** Photo d'une signature sur papier : enlève le papier (même avec des ombres) et garde l'encre. */
    fun enleverPapier(chemin: String): String? {
        val src = BitmapFactory.decodeFile(chemin)?.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        fun lum(c: Int) = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10
        if (px.count { it ushr 24 < 40 } > px.size / 10) return enregistrer(src)   // déjà transparente
        // Clarté du papier autour de chaque point : le plus clair de chaque case, lissé entre les cases.
        val n = max(12, max(w, h) / 28); val gw = (w + n - 1) / n; val gh = (h + n - 1) / n
        val brut = FloatArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            val histo = IntArray(256); var total = 0
            for (y in gy * n until minOf(h, gy * n + n) step 2) for (x in gx * n until minOf(w, gx * n + n) step 2) { histo[lum(px[y * w + x])]++; total++ }
            var reste = total / 10; var v = 255
            while (v > 0 && reste - histo[v] >= 0) { reste -= histo[v]; v-- }
            brut[gy * gw + gx] = v.toFloat()
        }
        val papier = FloatArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            var m = 0f
            for (b in maxOf(0, gy - 1)..minOf(gh - 1, gy + 1)) for (a in maxOf(0, gx - 1)..minOf(gw - 1, gx + 1)) m = max(m, brut[b * gw + a])
            papier[gy * gw + gx] = m
        }
        var g = w; var d = -1; var ht = h; var bs = -1; var encre = 0
        for (y in 0 until h) for (x in 0 until w) {
            val fx = ((x.toFloat() / n) - .5f).coerceIn(0f, gw - 1f); val fy = ((y.toFloat() / n) - .5f).coerceIn(0f, gh - 1f)
            val x0 = fx.toInt(); val y0 = fy.toInt(); val x1 = minOf(gw - 1, x0 + 1); val y1 = minOf(gh - 1, y0 + 1); val tx = fx - x0; val ty = fy - y0
            val fond = (papier[y0 * gw + x0] * (1 - tx) + papier[y0 * gw + x1] * tx) * (1 - ty) + (papier[y1 * gw + x0] * (1 - tx) + papier[y1 * gw + x1] * tx) * ty
            val c = px[y * w + x]
            // une encre de couleur est repérée par son canal le plus sombre
            val sombre = (lum(c) + minOf(Color.red(c), Color.green(c), Color.blue(c))) / 2f
            val a = (((fond - sombre) / max(30f, fond) - .20f) / .25f).coerceIn(0f, 1f)
            px[y * w + x] = (c and 0xFFFFFF) or ((a * 255).toInt() shl 24)
            if (a > .6f) { encre++; if (x < g) g = x; if (x > d) d = x; if (y < ht) ht = y; if (y > bs) bs = y }
        }
        if (encre < px.size / 5000 || encre > px.size * .6 || d - g < 8 || bs - ht < 8) return null
        src.setHasAlpha(true); src.setPixels(px, 0, w, 0, 0, w, h)
        g = maxOf(0, g - 4); ht = maxOf(0, ht - 4); d = minOf(w - 1, d + 4); bs = minOf(h - 1, bs + 4)
        return enregistrer(Bitmap.createBitmap(src, g, ht, d - g + 1, bs - ht + 1))
    }

    fun decouper(role: String, chemin: String) = if (role == "signature") enleverPapier(chemin) else enleverFond(chemin)

    /** Supprime les images qui ne servent plus à aucune carte. */
    fun menage(cartes: List<Carte>) {
        val utiles = cartes.flatMap { k -> k.calques.flatMap { listOf(it.fichier, it.original) } + k.fondImage }.toSet()
        File(ctx.filesDir, "images").listFiles()?.forEach { if (it.path !in utiles) it.delete() }
    }

    // ---------- Partage ----------
    private fun fichierPartage(carte: Carte, nom: String?): Uri {
        val dos = File(ctx.cacheDir, "partage").apply { mkdirs() }
        dos.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
        val f = File(dos, "carte_${System.currentTimeMillis()}.jpg")
        f.outputStream().use { Rendu.bitmap(ctx, carte, carte.w, nom, false).compress(Bitmap.CompressFormat.JPEG, 94, it) }
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fichiers", f)
    }

    fun installees() = listOf("com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business")
        .filter { runCatching { ctx.packageManager.getPackageInfo(it.first, 0) }.isSuccess }

    private fun base(uri: Uri) = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", uri) }

    /** Ouvre WhatsApp sur la discussion du contact, carte prête. L'utilisateur appuie lui-même sur Envoyer. */
    fun versWhatsApp(carte: Carte, d: Destinataire): Intent? {
        val dispo = installees().map { it.first }
        val paquet = appli.takeIf { it in dispo } ?: dispo.firstOrNull() ?: return null
        return base(fichierPartage(carte, d.nomCarte)).setPackage(paquet)
            .putExtra("jid", "${d.cle}@s.whatsapp.net")
            .putExtra(Intent.EXTRA_TEXT, Rendu.texteFinal(legende, d.nomCarte, false))
    }

    fun partager(carte: Carte, nom: String?): Intent = Intent.createChooser(base(fichierPartage(carte, nom)), "Partager la carte")

    fun galerie(carte: Carte, nom: String?) {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "MeromWish_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Merom Wish")
        }
        val u = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("galerie indisponible")
        ctx.contentResolver.openOutputStream(u)!!.use { Rendu.bitmap(ctx, carte, carte.w * 3 / 2, nom, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
