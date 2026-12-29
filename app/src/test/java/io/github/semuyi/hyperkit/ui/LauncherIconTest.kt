package io.github.semuyi.hyperkit.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.graphics.createBitmap
import io.github.semuyi.hyperkit.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LauncherIconTest {
    @Test fun launcherAndSplashUseTheSameAdaptiveIcon() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals(R.mipmap.ic_launcher, app.applicationInfo.icon)
        val theme = app.resources.newTheme().apply { applyStyle(R.style.AppTheme, true) }
        val splash = android.util.TypedValue()
        assertTrue(theme.resolveAttribute(android.R.attr.windowSplashScreenAnimatedIcon, splash, true))
        assertEquals(app.applicationInfo.icon, splash.resourceId)
        val icon = app.resources.getDrawable(splash.resourceId, theme) as AdaptiveIconDrawable
        assertNotNull(icon.background)
        assertNotNull(icon.foreground)
        assertNotNull(icon.monochrome)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun foregroundAndMonochromeShareTheSafeArtwork() {
        val app = RuntimeEnvironment.getApplication()
        val icon = app.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        fun render(layer: android.graphics.drawable.Drawable): Bitmap {
            val image = createBitmap(108, 108)
            layer.setBounds(0, 0, image.width, image.height)
            layer.draw(Canvas(image))
            return image
        }
        val foreground = render(icon.foreground)
        assertTrue(foreground.sameAs(render(requireNotNull(icon.monochrome))))
        assertEquals(Color.WHITE, foreground.getPixel(54, 54))
        assertEquals(app.getColor(R.color.ic_launcher_background), render(icon.background).getPixel(54, 54))
        for (y in 0 until 108) for (x in 0 until 108) {
            if (Color.alpha(foreground.getPixel(x, y)) <= 127) continue
            val dx = x + .5 - 54
            val dy = y + .5 - 54
            assertTrue("Mark clipped at $x,$y", dx * dx + dy * dy <= 33 * 33)
        }
    }
}
