package app.nubi.ui

import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.nubi.ui.theme.LienzoOscuro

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
 *
 * El vídeo se enseña ENTERO, sin recortar (VideoView ya hace esto por
 * defecto): como el contenido tiene textos y avisos cerca de los bordes del
 * encuadre, recortar para llenar la pantalla (probado y descartado) se
 * comía parte de esos textos. Se prefiere la pequeña franja arriba y abajo
 * que deja un vídeo 9:16 en un móvil más alargado, antes que perder texto.
 *
 * Esa franja se pinta con DOS colores, no uno: como [VideoView] centra el
 * vídeo (mismo hueco arriba y abajo), la mitad superior de la pantalla cae
 * siempre dentro del hueco de arriba, y la mitad inferior dentro del de
 * abajo. Arriba, [COLOR_FRANJA_SUPERIOR] (0x201C36): el brillo lila de
 * fondo() en video_tutorial.py es tan ancho y difuminado que en toda la
 * franja superior del vídeo queda prácticamente plano, en ese tono —
 * comprobado renderizando el fotograma y leyendo el píxel. Abajo,
 * [LienzoOscuro] (0x161423): el lienzo liso de siempre, lejos del brillo.
 * Un solo color no bastaba porque esos dos tonos del propio vídeo son
 * distintos; con dos mitades, cada una se funde con la parte del vídeo que
 * tiene justo al lado.
 *
 * [VideoView] usa [android.view.SurfaceView] por debajo, y Android tiene un
 * fallo conocido con esto: si un segundo vídeo se abre dentro de la misma
 * sesión de la app justo después de que el primero se reprodujera (p. ej.
 * al borrar la cuenta y crear otro bebé sin cerrar la app), la superficie
 * del anterior a veces no se libera a tiempo y el nuevo se queda mudo —
 * fondo y "Saltar" se ven, pero el vídeo nunca arranca. Por eso se guarda
 * la referencia al VideoView y, al salir de esta pantalla (ver/saltar/
 * error), se fuerza [VideoView.stopPlayback] explícitamente en vez de
 * confiar solo en que Android lo libere por su cuenta al desmontar la
 * vista.
 */
private val COLOR_FRANJA_SUPERIOR = Color(0xFF201C36)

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

    val referenciaVideoView = remember { mutableStateOf<VideoView?>(null) }
    DisposableEffect(Unit) {
        onDispose { referenciaVideoView.value?.stopPlayback() }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().background(COLOR_FRANJA_SUPERIOR))
            Box(Modifier.weight(1f).fillMaxWidth().background(LienzoOscuro))
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    referenciaVideoView.value = this
                    setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$idRecurso"))
                    setOnCompletionListener { alTerminarActual() }
                    setOnErrorListener { _, _, _ -> alTerminarActual(); true }
                    setOnPreparedListener { reproductor: MediaPlayer ->
                        reproductor.isLooping = false
                        start()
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
