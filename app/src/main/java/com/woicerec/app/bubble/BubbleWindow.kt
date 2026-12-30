package com.woicerec.app.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Ventana sobre las demás apps con la burbuja. Se arrastra a cualquier altura y se pega al borde más
 * cercano; al arrastrarla aparece una X abajo, y soltarla ahí la quita. Usar solo desde el hilo principal.
 */
class BubbleWindow(
    private val context: Context,
    private val state: BubbleState,
    private val onDismiss: () -> Unit,
    private val content: @Composable (inner: @Composable () -> Unit) -> Unit,
    /** El segundo valor dice si los botones se abren con animación o ya aparecen abiertos. */
    private val pill: @Composable (BubbleLook, Boolean) -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private var bubble: Shown? = null
    /** Ventanas ya reemplazadas, que siguen debajo hasta que la nueva se haya dibujado. */
    private val leaving = mutableListOf<Shown>()
    private var look = BubbleLook.READY
    private var trash: Shown? = null
    private var overTrash by mutableStateOf(false)
    private var settling: ValueAnimator? = null

    val isShowing: Boolean get() = bubble != null

    /** Devuelve false si Android no la dejó aparecer. */
    fun show(): Boolean {
        if (bubble != null) return true
        if (!canShow(context)) return false
        val params = params().apply {
            y = state.top ?: (120 * density).roundToInt()
        }
        // Al volver a aparecer muestra los botones.
        state.collapsed.value = false
        if (look == BubbleLook.CLOSED) look = BubbleLook.OPEN
        return place(params, opening = false)
    }

    /** Cambia lo que muestra la píldora. */
    fun look(next: BubbleLook) {
        look = next
        refresh()
    }

    /**
     * Pone otra ventana con el tamaño nuevo encima de la anterior, en vez de cambiarle el tamaño. Pegada a
     * la derecha, agrandarla la mueve, y Android dibuja un cuadro con lo anterior en el lugar equivocado.
     */
    private fun refresh() {
        val old = bubble ?: return
        // Con el dedo encima o yendo hacia el borde espera: al terminar se vuelve a llamar.
        if (old.look == look || (old.root as DragLayout).touched || settling?.isRunning == true) return
        val params = params().apply { y = old.params.y }
        if (!place(params, opening = old.look == BubbleLook.CLOSED && look == BubbleLook.OPEN)) return
        leaving += old
        bubble?.root?.doOnPreDraw { it.postDelayed({ if (leaving.remove(old)) old.remove() }, OVERLAP_MS) }
    }

    private fun place(params: LayoutParams, opening: Boolean): Boolean {
        val look = look
        val shown = Shown(DragLayout(context), params, look) { pill(look, opening) }
        shown.dock(state.onLeft)
        if (!shown.add()) return false
        bubble = shown
        return true
    }

    fun hide() {
        settling?.cancel()
        settling = null
        state.dragging = false
        hideTrash()
        bubble?.remove()
        bubble = null
        leaving.forEach { it.remove() }
        leaving.clear()
    }

    private fun showTrash() {
        if (trash != null) return
        overTrash = false
        val params = params().apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (32 * density).roundToInt()
            flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
        }
        trash = Shown(FrameLayout(context), params, null) { Trash(overTrash) }.takeIf { it.add() }
    }

    private fun hideTrash() {
        trash?.remove()
        trash = null
    }

    private fun params() = LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        // Sin foco: el teclado y el botón Atrás siguen siendo de la app de abajo.
        LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
    )

    /** Una ventana con contenido de Compose, que fuera de una Activity necesita su propio ciclo de vida. */
    private inner class Shown(
        val root: FrameLayout,
        val params: LayoutParams,
        val look: BubbleLook?,
        body: @Composable () -> Unit,
    ) {
        private val owner = Owner()

        init {
            root.setViewTreeLifecycleOwner(owner)
            root.setViewTreeSavedStateRegistryOwner(owner)
            root.addView(ComposeView(context).apply { setContent { content(body) } })
        }

        fun dock(left: Boolean) {
            params.gravity = Gravity.TOP or if (left) Gravity.LEFT else Gravity.RIGHT
        }

        fun add(): Boolean = try {
            windows.addView(root, params)
            owner.registry.currentState = Lifecycle.State.RESUMED
            true
        } catch (e: RuntimeException) {
            // Por ejemplo, si se quitó el permiso justo ahora.
            Log.w("BubbleWindow", "Android no dejó mostrar la burbuja", e)
            owner.registry.currentState = Lifecycle.State.DESTROYED
            false
        }

        fun update() {
            if (root.isAttachedToWindow) windows.updateViewLayout(root, params)
        }

        fun remove() {
            owner.registry.currentState = Lifecycle.State.DESTROYED
            runCatching { windows.removeView(root) }
        }
    }

    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performRestore(null as Bundle?)
            registry.currentState = Lifecycle.State.CREATED
        }
    }

    /** Se queda con el gesto solo si el dedo se mueve; los toques llegan a los botones. */
    private inner class DragLayout(context: Context) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        /** Hay un dedo encima: cambiar de ventana ahora cortaría el gesto. */
        var touched = false
            private set
        /** Espacio de la pantalla sin las barras del sistema. */
        private val area = Rect()

        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) touched = true
            val handled = super.dispatchTouchEvent(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                touched = false
                refresh()
            }
            return handled
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = false
                    downX = e.rawX
                    downY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                    startDrag()
                    // En un gesto muy rápido puede ser el único movimiento que llega.
                    if (dragging) drag(e)
                }
            }
            return dragging
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) startDrag()
                    if (dragging) drag(e)
                }
                MotionEvent.ACTION_UP -> if (dragging) {
                    drag(e)
                    drop(dismiss = overTrash)
                }
                MotionEvent.ACTION_CANCEL -> if (dragging) drop(dismiss = false)
            }
            return true
        }

        private fun startDrag() {
            // Si ya la reemplazó otra ventana, no se arrastra.
            val shown = bubble?.takeIf { it.root === this } ?: return
            settling?.cancel()
            dragging = true
            state.dragging = true
            getWindowVisibleDisplayFrame(area)
            val at = IntArray(2).also(::getLocationOnScreen)
            startX = at[0] - area.left
            startY = at[1] - area.top
            // Mientras se arrastra, la posición se cuenta siempre desde la izquierda.
            shown.params.gravity = Gravity.TOP or Gravity.LEFT
            showTrash()
        }

        private fun drag(e: MotionEvent) {
            val shown = bubble ?: return
            shown.params.x = BubbleState.inside(startX + (e.rawX - downX).roundToInt(), width, area.width())
            shown.params.y = BubbleState.inside(startY + (e.rawY - downY).roundToInt(), height, area.height())
            shown.update()
            overTrash = trash?.root?.let { near(it, e.rawX, e.rawY) } ?: false
        }

        private fun near(target: View, x: Float, y: Float): Boolean {
            val at = IntArray(2).also(target::getLocationOnScreen)
            val reach = 72 * density
            return abs(x - at[0] - target.width / 2f) < reach && abs(y - at[1] - target.height / 2f) < reach
        }

        private fun drop(dismiss: Boolean) {
            dragging = false
            state.dragging = false
            hideTrash()
            val shown = bubble ?: return
            if (dismiss) {
                onDismiss()
                return
            }
            val params = shown.params
            state.onLeft = BubbleState.docksLeft(params.x, width, area.width())
            state.top = params.y
            val goal = if (state.onLeft) 0 else area.width() - width
            settling = ValueAnimator.ofInt(params.x, goal).apply {
                duration = 320
                interpolator = OvershootInterpolator(1.2f)
                addUpdateListener {
                    params.x = it.animatedValue as Int
                    // Al llegar se ancla a ese borde: así crece y se achica hacia el centro.
                    if (it.animatedFraction == 1f) {
                        shown.dock(state.onLeft)
                        params.x = 0
                    }
                    shown.update()
                }
                doOnEnd { refresh() }
                start()
            }
        }
    }

    companion object {
        /** Lo que siguen juntas la ventana nueva y la anterior. Muestran lo mismo, así que no se nota. */
        private const val OVERLAP_MS = 100L

        fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)
    }
}

/** La X donde se suelta la burbuja para quitarla. */
@Composable
private fun Trash(over: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .padding(12.dp)
            .size(if (over) 76.dp else 64.dp)
            .background(if (over) colors.error else colors.inverseSurface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Close, "Quitar la burbuja", Modifier.size(28.dp),
            tint = if (over) colors.onError else colors.inverseOnSurface,
        )
    }
}
