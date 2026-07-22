package com.deskpad.app.input

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import com.deskpad.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class ShizukuStage {
    Missing,
    Stopped,
    PermissionRequired,
    PermissionDenied,
    Binding,
    Ready,
    Error,
}

data class ShizukuState(
    val stage: ShizukuStage = ShizukuStage.Stopped,
    val detail: String? = null,
    val privilegedUid: Int? = null,
)

object ShizukuInputClient {
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val PERMISSION_REQUEST = 42

    private lateinit var appContext: Context
    private var initialized = false
    private var binding = false
    private var service: IDeskpadInputService? = null

    private val _state = MutableStateFlow(ShizukuState())
    val state = _state.asStateFlow()

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShizukuInputService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("deskpad_input")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            .tag("deskpad-system-input")
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            binding = false
            service = IDeskpadInputService.Stub.asInterface(binder)
            _state.value = ShizukuState(
                stage = ShizukuStage.Ready,
                privilegedUid = runCatching { Shizuku.getUid() }.getOrNull(),
            )
        }

        override fun onServiceDisconnected(name: ComponentName) {
            binding = false
            service = null
            refresh()
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener {
        binding = false
        service = null
        refresh()
    }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
        if (requestCode == PERMISSION_REQUEST) {
            if (result == PackageManager.PERMISSION_GRANTED) bindService()
            else _state.value = ShizukuState(ShizukuStage.PermissionDenied)
        }
    }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
    }

    fun refresh() {
        if (!initialized) return
        val installed = runCatching {
            appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        }.isSuccess
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            binding = false
            service = null
            _state.value = ShizukuState(if (installed) ShizukuStage.Stopped else ShizukuStage.Missing)
            return
        }
        val permission = runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            val denied = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
            _state.value = ShizukuState(
                if (denied) ShizukuStage.PermissionDenied else ShizukuStage.PermissionRequired,
            )
            return
        }
        if (service?.asBinder()?.isBinderAlive == true) {
            _state.value = ShizukuState(
                ShizukuStage.Ready,
                privilegedUid = runCatching { Shizuku.getUid() }.getOrNull(),
            )
        } else {
            bindService()
        }
    }

    fun activate(context: Context) {
        initialize(context)
        when (_state.value.stage) {
            ShizukuStage.Missing -> openShizuku(context)
            ShizukuStage.Stopped -> openShizuku(context)
            ShizukuStage.PermissionRequired -> runCatching { Shizuku.requestPermission(PERMISSION_REQUEST) }
                .onFailure { _state.value = ShizukuState(ShizukuStage.Error, it.message) }
            ShizukuStage.PermissionDenied -> openShizuku(context)
            ShizukuStage.Binding -> Unit
            ShizukuStage.Ready -> refresh()
            ShizukuStage.Error -> refresh()
        }
    }

    fun openManager(context: Context) = openShizuku(context)

    private fun bindService() {
        if (binding || service?.asBinder()?.isBinderAlive == true) return
        binding = true
        _state.value = ShizukuState(ShizukuStage.Binding)
        runCatching { Shizuku.bindUserService(userServiceArgs, connection) }
            .onFailure {
                binding = false
                service = null
                _state.value = ShizukuState(ShizukuStage.Error, it.message)
            }
    }

    private fun openShizuku(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        val intent = launch ?: Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE"),
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun move(dx: Float, dy: Float, x: Float, y: Float, displayId: Int): Boolean =
        call { it.movePointer(dx, dy, x, y, displayId) }

    fun tap(x: Float, y: Float, displayId: Int, double: Boolean): Boolean =
        call { it.tap(x, y, displayId, double) }

    fun scroll(vertical: Float, horizontal: Float, x: Float, y: Float, displayId: Int): Boolean =
        call { it.scroll(vertical, horizontal, x, y, displayId) }

    fun type(text: String, displayId: Int): Boolean = call { it.typeText(text, displayId) }

    fun key(keyCode: Int, displayId: Int): Boolean = call { it.pressKey(keyCode, displayId) }

    private inline fun call(block: (IDeskpadInputService) -> Unit): Boolean {
        val target = service?.takeIf { it.asBinder().isBinderAlive } ?: return false
        return runCatching { block(target) }
            .onFailure {
                service = null
                _state.value = ShizukuState(ShizukuStage.Error, it.message)
            }
            .isSuccess
    }
}
