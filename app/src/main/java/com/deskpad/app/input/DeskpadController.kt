package com.deskpad.app.input

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.KeyEvent
import com.deskpad.app.service.DeskpadAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class ControlMode { Direct, Compatibility }

data class DisplayTarget(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
)

data class DeskpadUiState(
    val mode: ControlMode = ControlMode.Direct,
    val backendReady: Boolean = false,
    val hasExternalDisplay: Boolean = false,
    val displayName: String? = null,
    val canType: Boolean = false,
    val statusLabel: String = "Preparando Shizuku",
    val activationTitle: String = "Activa el control directo",
    val activationMessage: String = "Shizuku permite que deskpad envíe un ratón y un teclado reales al propio Pixel.",
    val activationButton: String? = "Configurar Shizuku",
    val privilegedUid: Int? = null,
)

object DeskpadController {
    private const val PREFS = "deskpad"
    private const val PREF_MODE = "control_mode"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mode = MutableStateFlow(ControlMode.Direct)
    private val displayTarget = MutableStateFlow<DisplayTarget?>(null)
    private var initialized = false
    private lateinit var appContext: Context
    private var lastPointerX: Float? = null
    private var lastPointerY: Float? = null

    val state = combine(
        mode,
        displayTarget,
        ShizukuInputClient.state,
        DeskpadAccessibilityService.status,
    ) { selectedMode, display, shizuku, accessibility ->
        when (selectedMode) {
            ControlMode.Direct -> directState(display, shizuku)
            ControlMode.Compatibility -> DeskpadUiState(
                mode = selectedMode,
                backendReady = accessibility.serviceEnabled,
                hasExternalDisplay = display != null,
                displayName = display?.name,
                canType = accessibility.canType,
                statusLabel = if (accessibility.serviceEnabled) "Compatibilidad activa" else "Activa Accesibilidad",
                activationTitle = "Activa el modo compatible",
                activationMessage = "Este modo traduce los gestos a toques y escribe mediante Accesibilidad. No genera un ratón real.",
                activationButton = if (accessibility.serviceEnabled) null else "Abrir Accesibilidad",
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, DeskpadUiState())

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        val saved = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PREF_MODE, ControlMode.Direct.name)
        mode.value = runCatching { ControlMode.valueOf(saved.orEmpty()) }.getOrDefault(ControlMode.Direct)
        ShizukuInputClient.initialize(appContext)
        val manager = appContext.getSystemService(DisplayManager::class.java)
        fun refreshDisplays() {
            displayTarget.value = manager.displays
                .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && it.state == Display.STATE_ON }
                ?.let(::toTarget)
            lastPointerX = null
            lastPointerY = null
        }
        manager.registerDisplayListener(object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = refreshDisplays()
            override fun onDisplayRemoved(displayId: Int) = refreshDisplays()
            override fun onDisplayChanged(displayId: Int) = refreshDisplays()
        }, Handler(Looper.getMainLooper()))
        refreshDisplays()
    }

    fun refresh() {
        ShizukuInputClient.refresh()
        DeskpadAccessibilityService.refresh()
    }

    fun setMode(value: ControlMode) {
        mode.value = value
        lastPointerX = null
        lastPointerY = null
        if (::appContext.isInitialized) {
            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(PREF_MODE, value.name).apply()
        }
    }

    fun activate(context: Context) {
        when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.activate(context)
            ControlMode.Compatibility -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    fun openBackendSettings(context: Context) {
        when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.openManager(context)
            ControlMode.Compatibility -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    fun movePointer(normalizedX: Float, normalizedY: Float): Boolean {
        if (mode.value != ControlMode.Direct) return true
        val target = displayTarget.value ?: return false
        val x = normalizedX.coerceIn(0f, 1f) * (target.width - 1)
        val y = normalizedY.coerceIn(0f, 1f) * (target.height - 1)
        val dx = lastPointerX?.let { x - it } ?: 0f
        val dy = lastPointerY?.let { y - it } ?: 0f
        lastPointerX = x
        lastPointerY = y
        return ShizukuInputClient.move(dx, dy, x, y, target.id)
    }

    fun tap(x: Float, y: Float, double: Boolean = false): Boolean {
        val target = displayTarget.value ?: return false
        return when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.tap(
                x * (target.width - 1), y * (target.height - 1), target.id, double,
            )
            ControlMode.Compatibility -> DeskpadAccessibilityService.tap(x, y, double)
        }
    }

    fun scroll(x: Float, y: Float, amount: Float): Boolean {
        val target = displayTarget.value ?: return false
        return when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.scroll(
                vertical = amount,
                horizontal = 0f,
                x = x * (target.width - 1),
                y = y * (target.height - 1),
                displayId = target.id,
            )
            ControlMode.Compatibility -> DeskpadAccessibilityService.scroll(x, y, amount)
        }
    }

    fun type(value: String): Boolean {
        val target = displayTarget.value ?: return false
        return when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.type(value, target.id)
            ControlMode.Compatibility -> DeskpadAccessibilityService.type(value)
        }
    }

    fun deleteBackward(): Boolean = specialKey(KeyEvent.KEYCODE_DEL) {
        DeskpadAccessibilityService.deleteBackward()
    }

    fun enter(): Boolean = specialKey(KeyEvent.KEYCODE_ENTER) {
        DeskpadAccessibilityService.enter()
    }

    private inline fun specialKey(keyCode: Int, accessibilityAction: () -> Boolean): Boolean {
        val target = displayTarget.value ?: return false
        return when (mode.value) {
            ControlMode.Direct -> ShizukuInputClient.key(keyCode, target.id)
            ControlMode.Compatibility -> accessibilityAction()
        }
    }

    @Suppress("DEPRECATION")
    private fun toTarget(display: Display): DisplayTarget {
        val metrics = DisplayMetrics()
        display.getRealMetrics(metrics)
        return DisplayTarget(display.displayId, display.name, metrics.widthPixels, metrics.heightPixels)
    }

    private fun directState(display: DisplayTarget?, shizuku: ShizukuState): DeskpadUiState {
        val ready = shizuku.stage == ShizukuStage.Ready
        val (title, message, button) = when (shizuku.stage) {
            ShizukuStage.Missing -> Triple(
                "Instala Shizuku",
                "Es el puente que permite crear eventos reales de ratón y teclado sin root.",
                "Instalar Shizuku",
            )
            ShizukuStage.Stopped -> Triple(
                "Inicia Shizuku",
                "Ábrelo y actívalo mediante depuración inalámbrica; después vuelve a deskpad.",
                "Abrir Shizuku",
            )
            ShizukuStage.PermissionRequired -> Triple(
                "Autoriza deskpad",
                "Concede acceso a Shizuku para controlar el puntero y el teclado del propio Pixel.",
                "Conceder permiso",
            )
            ShizukuStage.PermissionDenied -> Triple(
                "Permiso denegado",
                "Autoriza deskpad desde la lista de aplicaciones permitidas de Shizuku.",
                "Abrir Shizuku",
            )
            ShizukuStage.Binding -> Triple(
                "Preparando control directo",
                "Conectando el motor de entrada del sistema…",
                null,
            )
            ShizukuStage.Ready -> Triple("Control directo listo", "", null)
            ShizukuStage.Error -> Triple(
                "No se pudo iniciar",
                shizuku.detail ?: "Revisa que Shizuku siga activo e inténtalo de nuevo.",
                "Reintentar",
            )
        }
        val label = when (shizuku.stage) {
            ShizukuStage.Ready -> if (shizuku.privilegedUid == 0) "Directo · root" else "Directo · Shizuku"
            ShizukuStage.Binding -> "Conectando Shizuku"
            ShizukuStage.Missing -> "Falta Shizuku"
            ShizukuStage.Stopped -> "Shizuku detenido"
            ShizukuStage.PermissionRequired -> "Falta autorización"
            ShizukuStage.PermissionDenied -> "Permiso denegado"
            ShizukuStage.Error -> "Error de Shizuku"
        }
        return DeskpadUiState(
            mode = ControlMode.Direct,
            backendReady = ready,
            hasExternalDisplay = display != null,
            displayName = display?.name,
            canType = ready && display != null,
            statusLabel = label,
            activationTitle = title,
            activationMessage = message,
            activationButton = button,
            privilegedUid = shizuku.privilegedUid,
        )
    }
}
