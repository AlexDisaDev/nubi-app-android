package app.nubi.ui

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.nubi.i18n.L10n

/**
 * Vídeo de bienvenida que se enseña una única vez, justo tras darse de alta
 * el primer bebé (ver TutorialOnboarding.kt y el nuevo "when" en
 * MainActivity.ContenidoApp): elige el vídeo según el idioma real del móvil
 * ([L10n.idiomaDelSistema], no el de Ajustes, porque este momento ocurre
 * antes de que el usuario haya podido tocar nada ahí) y al terminar —o al
 * tocar "Saltar"— entra en la app exactamente como siempre, en la pestaña
 * Hoy. Puerto de VistaTutorialOnboarding.swift (iOS).
 *
 * Se usa [VideoView] (sin [android.widget.MediaController] asociado, así que
 * no saca controles de sistema) en vez de ExoPlayer/media3 para no añadir
 * una dependencia nueva al proyecto.
 */
@Composable
fun PantallaVideoOnboarding(alTerminar: () -> Unit) {
    val contexto = LocalContext.current
    // AndroidView solo ejecuta "factory" una vez: los listeners de ahí se
    // quedan con la lambda de entonces. rememberUpdatedState evita que, si
    // esta pantalla llegara a recomponer, se llame a una versión antigua.
    val alTerminarActual by rememberUpdatedState(alTerminar)
    val nombreArchivo = remember { "tutorial_${L10n.idiomaDelSistema.rawValue}" }
    val idRecurso = remember {
        contexto.resources.getIdentifier(nombreArchivo, "raw", contexto.packageName)
    }

    // Sin el vídeo para este idioma (no debería pasar nunca: los cuatro van
    // empaquetados en res/raw), se entra directo en la app en vez de dejar
    // al usuario mirando una pantalla negra sin salida.
    if (idRecurso == 0) {
        LaunchedEffect(Unit) { alTerminarActual() }
        return
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val video = VideoViewRelleno(ctx)
                // VideoView centrado en un FrameLayout que recorta (clipChildren,
                // activado de serie en FrameLayout): el vídeo se escala para
                // LLENAR la pantalla (recortando un poco los lados o arriba/abajo
                // según el móvil) en vez de encogerse para que quepa entero, que
                // es lo que dejaba franjas negras con VideoView normal.
                FrameLayout(ctx).apply {
                    clipChildren = true
                    addView(
                        video,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER
                        )
                    )
                    video.setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$idRecurso"))
                    video.setOnCompletionListener { alTerminarActual() }
                    video.setOnErrorListener { _, _, _ -> alTerminarActual(); true }
                    video.setOnPreparedListener { reproductor: MediaPlayer ->
                        // Con el tamaño real del vídeo ya conocido, se puede
                        // calcular cuánto hay que escalar para llenar — antes de
                        // esto, onMeasure no tenía con qué comparar.
                        video.anchoVideo = reproductor.videoWidth
                        video.altoVideo = reproductor.videoHeight
                        video.requestLayout()
                        reproductor.isLooping = false
                        video.start()
                    }
                }
            }
        )

        Text(
            text = L10n.t("Saltar"),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 40.dp, end = 20.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                .clickable { alTerminarActual() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/**
 * [VideoView] normal encoge el vídeo para que quepa entero dentro del hueco
 * disponible (como `resizeAspect` en iOS), y como el vídeo es 9:16 y la
 * mayoría de móviles son más alargados que eso, sobraba hueco arriba y
 * abajo — las franjas negras que se veían.
 *
 * Aquí se hace lo contrario ("llenar y recortar", como `resizeAspectFill`
 * en iOS): se mide el vídeo más grande de lo que ocupa realmente el hueco,
 * lo justo para que cubra tanto el ancho como el alto, y el FrameLayout de
 * fuera (con clipChildren) recorta lo que sobra por los bordes. No hay
 * franjas negras; a cambio, se pierde un pelín de los laterales (o de
 * arriba/abajo) según la pantalla, igual que pasaría en iOS con
 * resizeAspectFill.
 */
private class VideoViewRelleno(contexto: Context) : VideoView(contexto) {
    var anchoVideo: Int = 0
    var altoVideo: Int = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val anchoDisponible = MeasureSpec.getSize(widthMeasureSpec)
        val altoDisponible = MeasureSpec.getSize(heightMeasureSpec)

        if (anchoVideo > 0 && altoVideo > 0 && anchoDisponible > 0 && altoDisponible > 0) {
            val escala = maxOf(
                anchoDisponible.toFloat() / anchoVideo,
                altoDisponible.toFloat() / altoVideo
            )
            setMeasuredDimension(
                (anchoVideo * escala).toInt(),
                (altoVideo * escala).toInt()
            )
        } else {
            // Todavía no se sabe el tamaño real del vídeo (antes de
            // onPrepared): de momento, ocupar todo el hueco disponible.
            setMeasuredDimension(anchoDisponible, altoDisponible)
        }
    }
}
