package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Matrix
import android.view.View
import android.widget.FrameLayout
import io.github.semuyi.hyperkit.config.Placement
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BarTransformTest {
    @Test fun nestedIconSlotsAreUnclippedOnlyUntilReset() {
        val context = RuntimeEnvironment.getApplication()
        val root = FrameLayout(context)
        val outer = FrameLayout(context).apply { clipToPadding = false }
        val inner = FrameLayout(context).apply { clipChildren = false }
        val first = View(context)
        val second = View(context)
        root.addView(outer)
        outer.addView(inner)
        inner.addView(first)
        inner.addView(second)
        val overflow = IconOverflow()
        overflow.allow(first, root)
        overflow.allow(second, root)
        assertFalse(outer.clipChildren)
        assertFalse(inner.clipToPadding)
        assertTrue(root.clipChildren && root.clipToPadding)
        overflow.restore()
        assertTrue(outer.clipChildren && !outer.clipToPadding)
        assertTrue(!inner.clipChildren && inner.clipToPadding)
    }

    @Test fun repeatedLayoutsPreserveSystemAnimationPropertiesAndResetExactly() {
        val view = View(RuntimeEnvironment.getApplication()).apply {
            layout(0, 0, 60, 30)
            translationX = 108f
            translationY = -1f
            scaleX = .95f
        }
        val position = BarTransform(view, Placement(-3, 2, 120))
        repeat(10) { position.apply() }
        fun point(x: Float, y: Float): FloatArray = floatArrayOf(x, y).also { requireNotNull(view.animationMatrix).mapPoints(it) }
        assertArrayEquals(floatArrayOf(24f, 19f), point(30f, 15f), .01f)
        assertArrayEquals(floatArrayOf(36f, 19f), point(40f, 15f), .01f)
        view.layout(0, 0, 120, 30)
        position.apply()
        assertArrayEquals(floatArrayOf(54f, 19f), point(60f, 15f), .01f)
        position.restore()
        assertTrue(view.animationMatrix?.isIdentity != false)
        assertEquals(108f, view.translationX, .01f)
        assertEquals(-1f, view.translationY, .01f)
        assertEquals(.95f, view.scaleX, .01f)
    }

    @Test fun existingAndLaterRomAnimationsAreNotOverwritten() {
        val view = View(RuntimeEnvironment.getApplication()).apply { layout(0, 0, 46, 24) }
        val position = BarTransform(view, Placement(2, 2, 105))
        val temporary = Matrix().apply { setTranslate(7f, -16f) }
        view.animationMatrix = temporary
        position.apply()
        assertEquals(temporary, view.animationMatrix)
        view.animationMatrix = null
        position.apply()
        assertNotNull(view.animationMatrix)
        view.animationMatrix = temporary
        position.restore()
        assertEquals(temporary, view.animationMatrix)
    }
}
