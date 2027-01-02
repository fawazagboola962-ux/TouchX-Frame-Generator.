package com.touchx.fg2.interpolation

import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.touchx.fg2.ui.TouchXTheme
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sin

class TestSurfaceActivity : ComponentActivity() {
    private lateinit var glView: GLSurfaceView
    private var renderFps by mutableFloatStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(TestRenderer { fps -> runOnUiThread { renderFps = fps } })
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        setContent {
            TouchXTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Text("INTERPOLATION TESTBENCH  %.0f FPS".format(renderFps),
                            color = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.height(8.dp))
                        Text("Cross-fades two test frames on its own surface. It does not estimate motion or change other apps.",
                            style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(16.dp))
                        AndroidView(factory = { glView },
                            modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); glView.onResume() }
    override fun onPause() { glView.onPause(); super.onPause() }
}

class TestRenderer(private val onFps: (Float) -> Unit) : GLSurfaceView.Renderer {
    private val interpolator = GlInterpolator()
    private val size = 256
    private val frameA = testFrame(32)
    private val frameB = testFrame(160)
    private var uploaded = false
    private var width = 0
    private var height = 0
    private var frames = 0
    private var last = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        interpolator.init(size, size)
        uploaded = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        if (last > 0) {
            frames++
            val elapsed = (now - last) / 1_000_000_000f
            if (elapsed >= 1f) { onFps(frames / elapsed); frames = 0; last = now }
        } else last = now

        // Double keeps precision: nanoTime is too large for Float
        val blend = ((sin(now / 1_000_000_000.0 * 2.0) + 1.0) / 2.0).toFloat()
        frameA.position(0)
        frameB.position(0)
        interpolator.render(
            if (uploaded) null else frameA,
            if (uploaded) null else frameB,
            blend)
        uploaded = true
        interpolator.drawToScreen(width, height)
    }

    /** A square at horizontal offset [left] on a dark background. */
    private fun testFrame(left: Int): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until size) for (x in 0 until size) {
            val inside = x in left until left + 64 && y in 96 until 160
            buf.put((if (inside) 229 else 20).toByte())
            buf.put((if (inside) 57 else 20).toByte())
            buf.put((if (inside) 53 else 28).toByte())
            buf.put(255.toByte())
        }
        buf.position(0)
        return buf
    }
}
