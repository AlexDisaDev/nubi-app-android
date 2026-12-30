package app.nubi.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import app.nubi.R
import app.nubi.data.EventoNombre
import app.nubi.data.EventosFunnel
import app.nubi.i18n.L10n
import app.nubi.ui.theme.NubiTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Las tres pantallas que se ven UNA SOLA VEZ, antes de PantallaLogin.
 *
 * Mismo patrón que TutorialOnboarding (SharedPreferences + StateFlow) y
 * gemelo de @AppStorage("nubi.onboardingVisto") en iOS (NubiApp.swift).
 * Empieza en false: a quien ya tenía sesión iniciada no le sale nunca,
 * porque ni siquiera pasa por el login.
 */
object PresentacionInicial {
    private const val PREFS = "nubi_onboarding"
    private const val CLAVE = "presentacion_vista"
    val visto = MutableStateFlow(true)
    private var cargado = false

    fun cargar(contexto: Context) {
        if (cargado) return
        cargado = true
        visto.value = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(CLAVE, false)
    }

    fun marcarVisto(contexto: Context) {
        visto.value = true
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(CLAVE, true).apply()
    }
}

/** Proporción real del PNG de las nubes (1080 × 214). */
private const val PROPORCION_NUBES = 214f / 1080f
private const val ULTIMA = 2

/**
 * No pide nada ni guarda nada: cuenta en tres frases para qué sirve Nubi,
 * para que quien acaba de instalarla no se encuentre un login a secas.
 *
 * Si llegó por un enlace de invitación, el token ya está guardado en
 * Compartir.invitacionPendiente antes de llegar aquí, así que pasar por
 * estas tres pantallas no lo pierde: al terminar, PantallaLogin enseña el
 * aviso de "Te han invitado a un bebé".
 */
@Composable
fun PantallaOnboarding(onTerminar: () -> Unit) {
    val colores = NubiTheme.colores
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val estadoPagina = rememberPagerState(pageCount = { ULTIMA + 1 })
    val pagina = estadoPagina.currentPage

    val altoNubes = (LocalConfiguration.current.screenWidthDp * PROPORCION_NUBES).dp

    // Salta también al deslizar, no solo al pulsar el botón: así se ve si
    // alguien llega a la tercera pantalla sin tocar "Continuar".
    LaunchedEffect(pagina) {
        EventosFunnel.registrar(
            EventoNombre.ONBOARDING_VIEWED,
            mapOf("pantalla" to (pagina + 1).toString())
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colores.lienzo)
    ) {
        // Detrás de todo y pegadas al borde de abajo, por debajo de la barra
        // de navegación del sistema.
        Image(
            painter = painterResource(R.drawable.nubes_onboarding),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                // El botón queda SOBRE las nubes, nunca encima de ellas: el
                // lila del botón y el de las nubes son casi el mismo y se
                // perdería el borde.
                .padding(bottom = altoNubes + 14.dp)
        ) {
            HorizontalPager(
                state = estadoPagina,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 0.dp)
            ) { indice ->
                PaginaOnboarding(indice)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                for (i in 0..ULTIMA) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (i == pagina) colores.lila else colores.tintaTenue)
                    )
                    if (i < ULTIMA) Spacer(Modifier.width(9.dp))
                }
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    if (pagina < ULTIMA) {
                        EventosFunnel.registrar(
                            EventoNombre.ONBOARDING_NEXT_TAPPED,
                            mapOf("pantalla" to (pagina + 1).toString())
                        )
                        ambito.launch { estadoPagina.animateScrollToPage(pagina + 1) }
                    } else {
                        EventosFunnel.registrar(EventoNombre.ONBOARDING_COMPLETED)
                        PresentacionInicial.marcarVisto(contexto)
                        onTerminar()
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colores.lila,
                    contentColor = colores.tinta
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
            ) {
                Text(
                    if (pagina == ULTIMA) L10n.t("Empezar con Nubi") else L10n.t("Continuar"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PaginaOnboarding(indice: Int) {
    val colores = NubiTheme.colores

    val titulo = when (indice) {
        0 -> L10n.t("Menos cansancio")
        1 -> L10n.t("Menos lágrimas por tantos despertares")
        else -> L10n.t("Menos improvisación")
    }
    val subtitulo = when (indice) {
        0 -> L10n.t("desde que sé cuándo mi bebé necesita dormir.")
        1 -> L10n.t("y más noches tranquilas.")
        else -> L10n.t("y más confianza en tu día a día.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            titulo,
            style = MaterialTheme.typography.displayLarge,
            fontSize = 44.sp,
            lineHeight = 46.sp,
            color = colores.tinta
        )
        Spacer(Modifier.height(12.dp))
        Text(
            subtitulo,
            style = MaterialTheme.typography.titleLarge,
            fontSize = 26.sp,
            lineHeight = 31.sp,
            color = colores.tintaSuave
        )

        Spacer(Modifier.weight(1f))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (indice) {
                0 -> Column(
                    modifier = Modifier.widthIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TarjetaAviso(IconoNubi.LUNA, colores.lila, L10n.t("Es hora de dormir"))
                    TarjetaAviso(IconoNubi.NUBE, colores.menta, L10n.t("Es hora de la siesta"))
                }

                1 -> Image(
                    painter = painterResource(R.drawable.bebe_dormido),
                    contentDescription = L10n.t("Bebé dormido"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth()
                )

                else -> Column(
                    modifier = Modifier.widthIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Pastilla(IconoNubi.LUNA, colores.lila, L10n.t("Sueño"))
                    Pastilla(IconoNubi.BIBERON, colores.mantequilla, L10n.t("Tomas"))
                    Pastilla(IconoNubi.PANAL, colores.cielo, L10n.t("Pañales"))
                }
            }
        }

        Spacer(Modifier.weight(1f))
    }
}

/** Imitación de un aviso del sistema: es un dibujo, no un control. */
@Composable
private fun TarjetaAviso(icono: IconoNubi, color: Color, titulo: String) {
    val colores = NubiTheme.colores
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colores.superficie)
            .border(1.dp, colores.separador, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 15.dp)
    ) {
        BadgeIcono(icono, colorFondo = color, colorIcono = colores.tinta, tamano = 40.dp, tamanoIcono = 18.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                titulo,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colores.tinta
            )
            Spacer(Modifier.height(3.dp))
            Text(
                L10n.t("Ventana ideal de sueño"),
                style = MaterialTheme.typography.bodySmall,
                color = colores.tintaTenue
            )
        }
    }
}

@Composable
private fun Pastilla(icono: IconoNubi, color: Color, texto: String) {
    val colores = NubiTheme.colores
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(colores.superficie)
            .border(1.dp, colores.separador, RoundedCornerShape(50))
            .padding(horizontal = 18.dp, vertical = 13.dp)
    ) {
        BadgeIcono(icono, colorFondo = color, colorIcono = colores.tinta, tamano = 38.dp, tamanoIcono = 17.5.dp)
        Spacer(Modifier.width(15.dp))
        Text(
            texto,
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = colores.tinta
        )
    }
}
