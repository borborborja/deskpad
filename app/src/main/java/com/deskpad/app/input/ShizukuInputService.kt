package com.deskpad.app.input

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.annotation.Keep

/** Runs as uid shell/root inside a Shizuku UserService process. */
@Keep
@SuppressLint("PrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi")
class ShizukuInputService : IDeskpadInputService.Stub {

    @Keep
    constructor()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    private val inputManager: Any by lazy {
        val global = Class.forName("android.hardware.input.InputManagerGlobal")
        global.getDeclaredMethod("getInstance").invoke(null)
            ?: error("InputManagerGlobal is unavailable")
    }

    private val injectMethod by lazy {
        inputManager.javaClass.getDeclaredMethod(
            "injectInputEvent",
            InputEvent::class.java,
            Int::class.javaPrimitiveType,
        ).apply { isAccessible = true }
    }

    private val setDisplayIdMethod by lazy {
        InputEvent::class.java.getDeclaredMethod("setDisplayId", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    private val setActionButtonMethod by lazy {
        MotionEvent::class.java.getDeclaredMethod("setActionButton", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    override fun movePointer(dx: Float, dy: Float, x: Float, y: Float, displayId: Int) {
        injectMouse(
            action = MotionEvent.ACTION_MOVE,
            x = x,
            y = y,
            displayId = displayId,
            relativeX = dx,
            relativeY = dy,
        )
    }

    override fun tap(x: Float, y: Float, displayId: Int, doubleTap: Boolean) {
        clickOnce(x, y, displayId)
        if (doubleTap) {
            Thread.sleep(105)
            clickOnce(x, y, displayId)
        }
    }

    private fun clickOnce(x: Float, y: Float, displayId: Int) {
        val downTime = SystemClock.uptimeMillis()
        injectMouse(
            action = MotionEvent.ACTION_DOWN,
            x = x,
            y = y,
            displayId = displayId,
            buttonState = MotionEvent.BUTTON_PRIMARY,
            actionButton = MotionEvent.BUTTON_PRIMARY,
            downTime = downTime,
        )
        Thread.sleep(32)
        injectMouse(
            action = MotionEvent.ACTION_UP,
            x = x,
            y = y,
            displayId = displayId,
            actionButton = MotionEvent.BUTTON_PRIMARY,
            downTime = downTime,
        )
    }

    override fun scroll(vertical: Float, horizontal: Float, x: Float, y: Float, displayId: Int) {
        injectMouse(
            action = MotionEvent.ACTION_SCROLL,
            x = x,
            y = y,
            displayId = displayId,
            verticalScroll = vertical,
            horizontalScroll = horizontal,
        )
    }

    override fun typeText(text: String, displayId: Int) {
        val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
            .getEvents(text.toCharArray()) ?: return
        events.forEach { event ->
            setDisplayIdMethod.invoke(event, displayId)
            inject(event, if (event.action == KeyEvent.ACTION_UP) WAIT_FOR_RESULT else ASYNC)
        }
    }

    override fun pressKey(keyCode: Int, displayId: Int) {
        val now = SystemClock.uptimeMillis()
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { action ->
            val event = KeyEvent(
                now,
                SystemClock.uptimeMillis(),
                action,
                keyCode,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                KeyEvent.FLAG_FROM_SYSTEM,
                InputDevice.SOURCE_KEYBOARD,
            )
            setDisplayIdMethod.invoke(event, displayId)
            inject(event, if (action == KeyEvent.ACTION_UP) WAIT_FOR_RESULT else ASYNC)
        }
    }

    private fun injectMouse(
        action: Int,
        x: Float,
        y: Float,
        displayId: Int,
        relativeX: Float = 0f,
        relativeY: Float = 0f,
        verticalScroll: Float = 0f,
        horizontalScroll: Float = 0f,
        buttonState: Int = 0,
        actionButton: Int = 0,
        downTime: Long = SystemClock.uptimeMillis(),
    ) {
        val properties = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coordinates = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = if (action == MotionEvent.ACTION_DOWN) 1f else 0f
            size = 1f
            setAxisValue(MotionEvent.AXIS_RELATIVE_X, relativeX)
            setAxisValue(MotionEvent.AXIS_RELATIVE_Y, relativeY)
            setAxisValue(MotionEvent.AXIS_VSCROLL, verticalScroll)
            setAxisValue(MotionEvent.AXIS_HSCROLL, horizontalScroll)
        })
        val event = MotionEvent.obtain(
            downTime,
            SystemClock.uptimeMillis(),
            action,
            1,
            properties,
            coordinates,
            0,
            buttonState,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0,
        )
        try {
            setDisplayIdMethod.invoke(event, displayId)
            if (actionButton != 0) setActionButtonMethod.invoke(event, actionButton)
            inject(event, ASYNC)
        } finally {
            event.recycle()
        }
    }

    private fun inject(event: InputEvent, mode: Int) {
        injectMethod.invoke(inputManager, event, mode)
    }

    override fun destroy() {
        System.exit(0)
    }

    private companion object {
        const val ASYNC = 0
        const val WAIT_FOR_RESULT = 1
    }
}
