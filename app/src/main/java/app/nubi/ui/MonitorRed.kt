package app.nubi.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nubi.BuildConfig
import app.nubi.i18n.L10n
import app.nubi.ui.theme.NubiTheme
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/**
 * Vigila si el móvil tiene conexión de verdad (wifi o datos), para poder
 * avisar en pantalla en vez de fallar en silencio. No decide nada de la
 * sesión ni de la sincronización (eso sigue en MainActivity/Sincronizador):
 * esto es solo el indicador visual, igual que MonitorRed.swift en iOS.
 */
object MonitorRed {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var estado: StateFlow<Boolean>
    private var iniciado = false

    /** Solo para el botón "[Debug] Simular sin conexión" (ver Pantallas.kt). */
    private val forzadoSinConexionDebug = MutableStateFlow(false)

    /** Hay que llamarlo una vez, con el contexto de la aplicación (NubiApplication). */
    fun iniciar(contexto: Context) {
        if (iniciado) return
        iniciado = true
        val cm = contexto.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val flujo = callbackFlow {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(red: Network, capacidades: NetworkCapabilities) {
                    trySend(capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                }
                override fun onLost(red: Network) { trySend(false) }
                override fun onUnavailable() { trySend(false) }
            }
            // Estado inicial real (no esperar al primer callback): evita un
            // parpadeo de "sin conexión" al abrir la app con red de sobra.
            val activa = cm.getNetworkCapabilities(cm.activeNetwork)
            trySend(activa?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                activa.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
            awaitClose { cm.unregisterNetworkCallback(callback) }
        }
        estado = flujo.stateIn(alcance, kotlinx.coroutines.flow.SharingStarted.Eagerly, true)
    }

    @Composable
    fun conectado(): State<Boolean> {
        val real by estado.collectAsState()
        val forzado by forzadoSinConexionDebug.collectAsState()
        return remember(real, forzado) { mutableStateOf(real && !forzado) }
    }

    /** Solo en builds de depuración: fuerza la banda 3 s sin modo avión. */
    fun simularSinConexion(segundos: Long = 3) {
        if (!BuildConfig.DEBUG) return
        forzadoSinConexionDebug.value = true
        alcance.launch {
            delay(segundos * 1000)
            forzadoSinConexionDebug.value = false
        }
    }
}

/**
 * Banda fina y discreta pegada arriba cuando no hay conexión, en cualquier
 * pantalla de la app (login incluido). Mismo tono que el resto de avisos de
 * Nubi: informa sin alarmar, en amarillo mantequilla (no rojo).
 */
@Composable
fun BandaSinConexion() {
    val colores = NubiTheme.colores
    val conectado by MonitorRed.conectado()
    AnimatedVisibility(
        visible = !conectado,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it })
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(colores.mantequilla.copy(alpha = 0.18f))
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colores.mantequilla)
                )
                Text(
                    L10n.t("Sin conexión. Tus cambios se guardan y se sincronizan solos al recuperar señal"),
                    color = colores.tinta,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}
