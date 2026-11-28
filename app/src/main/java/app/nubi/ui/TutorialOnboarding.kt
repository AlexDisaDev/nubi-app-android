package app.nubi.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * true justo entre "se acaba de registrar el primer bebé" y "ya se vio (o
 * se saltó) el vídeo de bienvenida" — ver Pantallas.kt (crearBebe) y
 * PantallaTutorialOnboarding. Empieza en false para TODO EL MUNDO, incluida
 * una cuenta que ya tenía bebé antes de esta actualización: nada la pone a
 * true salvo crearBebe(), así que a esas cuentas esta pantalla no les sale
 * nunca. Mismo patrón que ModoPresentacion (SharedPreferences + StateFlow).
 * Gemelo de @AppStorage("nubi.tutorialPendiente") en iOS (NubiApp.swift).
 */
object TutorialOnboarding {
    private const val PREFS = "nubi_onboarding"
    private const val CLAVE = "tutorial_pendiente"
    val pendiente = MutableStateFlow(false)
    private var cargado = false

    fun cargar(contexto: Context) {
        if (cargado) return
        cargado = true
        pendiente.value = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(CLAVE, false)
    }

    fun marcarPendiente(contexto: Context) {
        fijar(contexto, true)
    }

    fun marcarVisto(contexto: Context) {
        fijar(contexto, false)
    }

    private fun fijar(contexto: Context, valor: Boolean) {
        pendiente.value = valor
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(CLAVE, valor).apply()
    }
}
