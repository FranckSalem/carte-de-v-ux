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
