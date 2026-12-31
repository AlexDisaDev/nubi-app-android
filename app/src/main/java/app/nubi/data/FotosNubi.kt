package app.nubi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Dónde y cómo se guardan las fotos de "Alimentación" (ComidaComplementaria.
 * fotos): siempre como ficheros dentro del almacenamiento privado de la app
 * (filesDir/fotos), nunca como bytes sueltos ni como content:// de otra app
 * — así el campo "fotos: List<String>" de Modelos.kt puede ser siempre una
 * ruta de fichero normal y corriente.
 */
object FotosNubi {

    /**
     * Contexto de la app, para los sitios que convierten fotos sin tener uno a
     * mano (el Sincronizador traduce base64 a fichero dentro de lambdas sin
     * contexto). Lo deja puesto NubiApplication al arrancar.
     */
    private var appContexto: Context? = null

    fun iniciar(contexto: Context) {
        appContexto = contexto.applicationContext
    }

    private fun carpeta(contexto: Context): File {
        val dir = File(contexto.filesDir, "fotos")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** Fichero vacío nuevo, listo para que la cámara del sistema escriba en él. */
    fun nuevoFichero(contexto: Context): File =
        File(carpeta(contexto), "foto_${nuevoId()}.jpg")

    /** Uri de contenido (vía FileProvider) que se le pasa a la app de cámara. */
    fun uriParaFichero(contexto: Context, fichero: File): Uri =
        FileProvider.getUriForFile(contexto, "${contexto.packageName}.fileprovider", fichero)

    /**
     * Copia el contenido de una Uri ajena (por ejemplo, la que devuelve el
     * selector de fotos de la galería) a un fichero propio, y devuelve su
     * ruta. Así todas las fotos guardadas viven siempre en el mismo sitio,
     * vengan de la cámara o de la galería.
     */
    fun copiarDesdeUri(contexto: Context, uri: Uri): String? {
        val destino = nuevoFichero(contexto)
        return try {
            contexto.contentResolver.openInputStream(uri)?.use { entrada ->
                destino.outputStream().use { salida -> entrada.copyTo(salida) }
            }
            destino.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    // -----------------------------------------------------------------
    // La foto de una comida
    // -----------------------------------------------------------------
    //
    // Una sola por comida y comprimida a ~1024 px / calidad 60, que da unos
    // 70 KB de JPEG (≈90 KB ya en base64). Ese es el peso que acaba ocupando
    // en la columna "fotos" de comidas_complementarias, porque la foto viaja
    // a Supabase dentro de la propia fila, igual que la del bebé en
    // fotos_bebe. En el móvil se sigue guardando como fichero y no dentro del
    // modelo: nubi.json se reescribe entero en cada guardado (ver
    // AlmacenLocal), así que meter ahí los bytes de las fotos haría lento
    // cada cambio.

    const val LADO_COMIDA = 1024
    private const val CALIDAD_COMIDA = 60

    /** Reduce y recomprime un JPEG ya guardado, sobre su propio fichero. */
    fun comprimirComida(fichero: File): Boolean = try {
        val original = BitmapFactory.decodeFile(fichero.absolutePath)
        if (original == null) false else {
            escribirJpeg(original, fichero)
            true
        }
    } catch (e: Exception) {
        false
    }

    /** Copia una Uri de la galería a un fichero propio, ya comprimido. */
    fun comprimirDesdeUri(contexto: Context, uri: Uri): String? = try {
        val original = contexto.contentResolver.openInputStream(uri)
            ?.use { BitmapFactory.decodeStream(it) }
        if (original == null) null else {
            val destino = nuevoFichero(contexto)
            escribirJpeg(original, destino)
            destino.absolutePath
        }
    } catch (e: Exception) {
        null
    }

    private fun escribirJpeg(original: Bitmap, destino: File) {
        val escala = LADO_COMIDA.toFloat() / maxOf(original.width, original.height)
        val lista = if (escala < 1f) {
            Bitmap.createScaledBitmap(
                original,
                (original.width * escala).toInt().coerceAtLeast(1),
                (original.height * escala).toInt().coerceAtLeast(1),
                true
            )
        } else {
            original
        }
        destino.outputStream().use { lista.compress(Bitmap.CompressFormat.JPEG, CALIDAD_COMIDA, it) }
    }

    /**
     * De ruta local a base64, para subirla. Devuelve null si el fichero ya no
     * está: una foto que falta no debe impedir que la comida se sincronice.
     */
    fun base64DeRuta(ruta: String): String? = try {
        val f = File(ruta)
        if (!f.exists()) null else Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
    } catch (e: Exception) {
        null
    }

    /** El inverso: de base64 bajado del servidor a un fichero de este móvil. */
    fun guardarDesdeBase64(contexto: Context, base64: String): String? = try {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val destino = nuevoFichero(contexto)
        destino.writeBytes(bytes)
        destino.absolutePath
    } catch (e: Exception) {
        null
    }

    /** Como la anterior, usando el contexto que dejó NubiApplication. */
    fun guardarDesdeBase64(base64: String): String? =
        appContexto?.let { guardarDesdeBase64(it, base64) }

    /** Una cadena guardada: ¿es una ruta de este móvil o base64 del servidor? */
    fun esRuta(valor: String): Boolean = valor.startsWith("/")

    /** Borra el fichero de una foto (al quitarla de la hoja o borrar la comida). */
    fun borrar(ruta: String) {
        try {
            File(ruta).delete()
        } catch (e: Exception) {
            // Si ya no está, no pasa nada: el objetivo (que no exista) ya se cumple.
        }
    }

    /**
     * Foto de perfil del bebé: la lee de una Uri (galería o cámara), la
     * redimensiona a un máximo de 400px de lado y la codifica en base64
     * como JPEG al 70% — igual que iOS (ver NubiApp.resized y
     * bebe.fotoData en el repo de iOS, y backend/015_foto_bebe.sql). No se
     * guarda como fichero propio: al pesar poco ya redimensionada, vive
     * directamente en DatosNubi.fotoPerfilBase64, igual que el resto de
     * campos que no son listas.
     *
     * Devuelve null si la Uri no se puede leer o decodificar como imagen.
     */
    fun comprimirParaPerfil(contexto: Context, uri: Uri, ladoMaximo: Int = 400): String? {
        val original = try {
            contexto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        } ?: return null

        val escala = ladoMaximo.toFloat() / maxOf(original.width, original.height)
        val redimensionada = if (escala < 1f) {
            Bitmap.createScaledBitmap(
                original,
                (original.width * escala).toInt().coerceAtLeast(1),
                (original.height * escala).toInt().coerceAtLeast(1),
                true
            )
        } else {
            original
        }

        val salida = ByteArrayOutputStream()
        redimensionada.compress(Bitmap.CompressFormat.JPEG, 70, salida)
        return Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
    }

    /** El inverso de comprimirParaPerfil: de base64 a Bitmap, para pintarla. */
    fun decodificarPerfil(base64: String): Bitmap? = try {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    }
}
