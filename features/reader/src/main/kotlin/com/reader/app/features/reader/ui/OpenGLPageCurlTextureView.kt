package com.reader.app.features.reader.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

internal fun computePageCurlCylinderAxis(progress: Float, radius: Float = 0.115f): Float {
    val t = progress.coerceIn(0f, 1f)
    val startAxis = 1.0f
    val endAxis = -radius - 0.045f
    return startAxis + (endAxis - startAxis) * t
}

internal fun computePageCurlRightmostEdgeX(cylX: Float, radius: Float = 0.115f): Float {
    if (cylX >= 1f) return 1f
    val halfPiArc = 0.5f * PI.toFloat() * radius
    val fed = 1f - cylX
    return if (fed < halfPiArc) {
        cylX + radius * sin(fed / radius)
    } else {
        cylX + radius
    }
}

/**
 * Hardware-accelerated OpenGL ES 2.0 3D cylindrical page-curl overlay built on [TextureView] + [EGL14].
 *
 * Unlike `GLSurfaceView` with `setZOrderOnTop(true)`, [TextureView] (`isOpaque = false`) composites
 * natively inside the standard Android View & Jetpack Compose z-order, so floating Reading Dock,
 * Spotlight dimmers, and modal bottom sheets render cleanly above it while transparent uncovered
 * pixels reveal the live next page underneath.
 */
internal class OpenGLPageCurlTextureView(context: Context) :
    TextureView(context),
    TextureView.SurfaceTextureListener {

    private var pendingRelease = java.util.concurrent.CountDownLatch(0)
    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null
    @Volatile
    private var surfaceReady = false
    @Volatile
    private var glInitFailed = false
    @Volatile
    private var surfaceWidth = 1
    @Volatile
    private var surfaceHeight = 1

    @Volatile
    private var renderProgress = 0f
    @Volatile
    private var targetInteractiveProgress = 0f
    @Volatile
    private var renderDirection = 1f
    @Volatile
    private var renderTouchY = 0.58f
    @Volatile
    private var paperColorR = 0.925f
    @Volatile
    private var paperColorG = 0.902f
    @Volatile
    private var paperColorB = 0.847f
    @Volatile
    private var hasUploadedTexture = false
    @Volatile
    private var curlGeneration = 0L

    val currentProgress: Float
        get() = renderProgress

    private var pendingGlReadyAction: (() -> Unit)? = null
    private var pendingGlFallbackAction: (() -> Unit)? = null
    private val pendingFallbackRunnable = Runnable {
        val fallback = pendingGlFallbackAction
        pendingGlReadyAction = null
        pendingGlFallbackAction = null
        fallback?.invoke()
    }

    var isCurling: Boolean = false
        private set

    private var origin = .5f
    private var finger = .5f
    private var bendSpeed = 0f
    private val sheet = SheetFold()
    private val settle = PaperSpring()
    private val flex = PaperSpring()
    private var grabX = 1f
    private var grip = 0f
    private var startGrip = 0f
    private var pinX = 1f
    private var pinY = .5f
    @Volatile private var pointer = 0L
    private var normalLoc = -1
    private var anchorLoc = -1
    private var radiusLoc = -1
    private var slopeLoc = -1

    private enum class CurlRenderMode {
        IDLE,
        INTERACTIVE,
        ANIMATED,
    }

    // EGL / GLES20 / Choreographer state owned exclusively by glThread
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var shaderProgram = 0
    private var pageTextureId = 0
    private var uploadedTexWidth = 0
    private var uploadedTexHeight = 0
    private var glChoreographer: Choreographer? = null
    private var vsyncScheduled = false
    private var renderMode = CurlRenderMode.IDLE
    private var previousFrameNs = 0L
    private var frameBudgetNs = 16_666_667L
    private var frames = 0
    private var missed = 0
    private var tracing = false
    private var animStartProgress = 0f
    private var animTargetProgress = 1f
    private var animStartTimeNs = 0L
    private var animDurationNs = 310_000_000L
    private var animGeneration = 0L
    private var animOnComplete: (() -> Unit)? = null

    // Cached GLES20 attribute & uniform locations (glThread only)
    private var posLoc = -1
    private var uvLoc = -1
    private var texLoc = -1
    private var progLoc = -1
    private var dirLoc = -1
    private var cylLoc = -1
    private var paperLoc = -1
    private var lightLoc = -1
    private var pixelLoc = -1
    private var aspectLoc = -1

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            // x, y, u, v (Android Bitmap top-left is u=0, v=0)
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 1f,
                    1f, -1f, 1f, 1f,
                    -1f, 1f, 0f, 0f,
                    1f, 1f, 1f, 0f,
                )
            )
            position(0)
        }

    private val vsyncFrameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        vsyncScheduled = false
        onGlVsyncFrame(frameTimeNanos)
    }

    private val wakePending = java.util.concurrent.atomic.AtomicBoolean()
    private val ensureVsyncRunnable = Runnable {
        wakePending.set(false)
        if (renderMode == CurlRenderMode.INTERACTIVE) {
            scheduleVsyncOnGlThread()
        }
    }

    init {
        // Keep TextureView permanently VISIBLE with alpha=1f so SurfaceTexture is always created
        // and updated cleanly; idle GL buffer stays cleared to transparent (0,0,0,0).
        isOpaque = false
        visibility = View.VISIBLE
        alpha = 1f
        surfaceTextureListener = this
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    fun setPaperSurfaceColor(colorInt: Int) {
        paperColorR = ((colorInt shr 16) and 0xFF) / 255f
        paperColorG = ((colorInt shr 8) and 0xFF) / 255f
        paperColorB = (colorInt and 0xFF) / 255f
    }

    private fun cancelPendingGlAction() {
        removeCallbacks(pendingFallbackRunnable)
        pendingGlReadyAction = null
        pendingGlFallbackAction = null
    }

    private fun scheduleVsyncOnGlThread() {
        if (vsyncScheduled || !surfaceReady) return
        val choreographer = glChoreographer ?: return
        vsyncScheduled = true
        choreographer.postFrameCallback(vsyncFrameCallback)
    }

    private fun clearGlBufferOnGlThread() {
        hasUploadedTexture = false
        renderProgress = 0f
        renderMode = CurlRenderMode.IDLE
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY && eglSurface !== EGL14.EGL_NO_SURFACE) {
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }
    }

    private fun onGlVsyncFrame(frameTimeNanos: Long) {
        if (!surfaceReady) return
        val interval = if (previousFrameNs == 0L) frameBudgetNs else frameTimeNanos - previousFrameNs
        previousFrameNs = frameTimeNanos
        if (tracing) {
            frames++
            missed += ((interval + frameBudgetNs / 2) / frameBudgetNs - 1).coerceAtLeast(0).toInt()
        }
        val seconds = (interval * 1e-9f).coerceIn(.001f, .05f)
        val previous = renderProgress
        finger += (renderTouchY - finger) * curlResponse(seconds)
        when (renderMode) {
            CurlRenderMode.IDLE -> return

            CurlRenderMode.INTERACTIVE -> {
                val sample = pointer
                val x = Float.fromBits((sample ushr 32).toInt())
                pinX = if (renderDirection > 0f) x else 1f - x
                pinY = Float.fromBits(sample.toInt())
                grip = 1f
                val target = targetInteractiveProgress.coerceIn(0f, 1f)
                val diff = target - renderProgress
                renderProgress = if (abs(diff) < 0.0015f) {
                    target
                } else {
                    renderProgress + diff * curlResponse(interval * 1e-9f)
                }
                trackBend(previous, seconds)
                drawGlFrame()
                if (abs(target - renderProgress) >= .0004f || abs(renderTouchY - finger) > .001f || bendSpeed > .04f || abs(flex.velocity) > .01f) {
                    scheduleVsyncOnGlThread()
                } else previousFrameNs = 0L
            }

            CurlRenderMode.ANIMATED -> {
                if (animGeneration != curlGeneration) return
                if (animStartTimeNs == 0L) {
                    animStartTimeNs = frameTimeNanos
                }
                val elapsedNs = (frameTimeNanos - animStartTimeNs).coerceAtLeast(0L)
                val rawT = if (animDurationNs <= 0L) {
                    1f
                } else {
                    (elapsedNs.toFloat() / animDurationNs.toFloat()).coerceIn(0f, 1f)
                }
                // Normalize by the actual remaining travel. Keep the finger
                // pinned until release, then let the free sheet pull it away.
                settle.advance(1f, 9f, if (elapsedNs == 0L) 0f else interval.toFloat() / animDurationNs)
                val eased = if (rawT >= 1f) 1f else settle.position.coerceIn(0f, 1f)
                grip = startGrip * (1f - eased)
                renderProgress = (animStartProgress + (animTargetProgress - animStartProgress) * eased)
                    .coerceIn(0f, 1f)
                trackBend(previous, seconds)
                if (rawT >= 1f) {
                    val completion = animOnComplete
                    animOnComplete = null
                    renderMode = CurlRenderMode.IDLE
                    // Keep the source opaque until the original page is restored.
                    if (animTargetProgress == 0f) drawGlFrame()
                    completion?.invoke()
                } else {
                    drawGlFrame()
                    scheduleVsyncOnGlThread()
                }
            }
        }
    }

    @Volatile private var textureUpdated: (() -> Unit)? = null
    private var onSurfaceLost: (() -> Unit)? = null

    fun showSnapshot(
        snapshot: Bitmap,
        forward: Boolean,
        touchY: Float,
        originY: Float,
        originX: Float,
        presented: () -> Unit,
        unavailable: () -> Unit,
    ) {
        cancelPendingGlAction()
        val budget = (1e9 / (display?.refreshRate ?: 60f).coerceIn(24f, 240f)).toLong()
        val gen = ++curlGeneration
        isCurling = true
        renderProgress = 0f
        renderDirection = if (forward) 1f else -1f
        renderTouchY = touchY
        onSurfaceLost = unavailable
        val fail: () -> Unit = {
            if (gen == curlGeneration) {
                isCurling = false
                textureUpdated = null
                onSurfaceLost = null
                unavailable()
            }
        }
        val start: () -> Unit = {
            val handler = glHandler
            if (handler == null || !surfaceReady) {
                fail()
            } else {
                handler.post {
                    if (curlGeneration != gen) return@post
                    previousFrameNs = 0L
                    origin = originY
                    grabX = if (forward) originX else 1f - originX
                    pinX = grabX
                    pinY = origin
                    grip = 0f
                    flex.position = 0f
                    flex.velocity = 0f
                    finger = touchY
                    bendSpeed = 0f
                    frameBudgetNs = budget
                    frames = 0
                    missed = 0
                    tracing = Log.isLoggable(TAG, Log.DEBUG)
                    uploadSnapshotOnGlThread(snapshot)
                    if (hasUploadedTexture) {
                        textureUpdated = { if (gen == curlGeneration) presented() }
                        drawGlFrame()
                    } else {
                        post { fail() }
                    }
                }
            }
        }
        when {
            surfaceReady -> start()
            !isAttachedToWindow || glInitFailed -> fail()
            else -> {
                pendingGlReadyAction = start
                pendingGlFallbackAction = fail
                postDelayed(pendingFallbackRunnable, 120L)
            }
        }
    }

    fun beginDrag(progress: Float, touchY: Float, touchX: Float) {
        val gen = curlGeneration
        glHandler?.post {
            if (gen == curlGeneration) renderMode = CurlRenderMode.INTERACTIVE
        }
        updateCurlProgress(progress, touchY, touchX)
    }

    fun updateCurlProgress(progress: Float, touchYFraction: Float, touchX: Float) {
        if (!isCurling) return
        // Publish both axes atomically so the GL thread cannot see a mixed event.
        pointer = (touchX.coerceIn(0f, 1f).toBits().toLong() shl 32) or
            touchYFraction.coerceIn(0f, 1f).toBits().toLong()
        targetInteractiveProgress = progress.coerceIn(0.003f, 0.985f)
        renderTouchY = touchYFraction.coerceIn(0f, 1f)
        val handler = glHandler ?: return
        if (wakePending.compareAndSet(false, true) && !handler.post(ensureVsyncRunnable)) {
            wakePending.set(false)
        }
    }

    fun settleInteractiveCurl(
        completeTurn: Boolean,
        animatedTap: Boolean,
        velocity: Float,
        onSettled: (completed: Boolean) -> Unit,
    ) {
        if (!isCurling) {
            onSettled(completeTurn)
            return
        }
        val gen = curlGeneration
        val target = if (completeTurn) 1f else 0f

        val handler = glHandler
        if (!surfaceReady || handler == null) {
            isCurling = false
            hasUploadedTexture = false
            renderProgress = 0f
            onSettled(completeTurn)
            return
        }

        handler.post {
            if (curlGeneration != gen) return@post
            renderMode = CurlRenderMode.ANIMATED
            animStartProgress = renderProgress
            val distance = abs(target - animStartProgress)
            val durationMs = settleMillis(distance, if (completeTurn) velocity else -velocity, animatedTap)
            val toward = if (completeTurn) velocity else -velocity
            startGrip = grip
            settle.position = 0f
            settle.velocity = if (animatedTap) 1.4f else
                (toward * durationMs / (1000f * distance.coerceAtLeast(.001f))).coerceIn(0f, 9f)
            animTargetProgress = target
            animStartTimeNs = 0L
            animDurationNs = durationMs * 1_000_000L
            animGeneration = gen
            animOnComplete = {
                post {
                    if (curlGeneration == gen) onSettled(completeTurn)
                }
            }
            scheduleVsyncOnGlThread()
        }
    }

    fun clearOverlay(cleared: () -> Unit) {
        val gen = curlGeneration
        glHandler?.post {
            if (gen != curlGeneration) return@post
            textureUpdated = {
                if (gen == curlGeneration) {
                    isCurling = false
                    onSurfaceLost = null
                    cleared()
                }
            }
            if (tracing) Log.d(TAG, "frames=$frames estimatedMissed=$missed budgetNs=$frameBudgetNs texture=${uploadedTexWidth}x$uploadedTexHeight")
            clearGlBufferOnGlThread()
        }
    }

    // ------------------------------------------------------------------
    // SurfaceTextureListener
    // ------------------------------------------------------------------

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        glInitFailed = false
        val thread = HandlerThread("LibreGLCurlThread").also { it.start() }
        val handler = Handler(thread.looper)
        glThread = thread
        glHandler = handler
        val previous = pendingRelease
        handler.post {
            // A replacement surface shares this view's EGL fields.
            previous.await()
            initGlOnThread(surface, surfaceWidth, surfaceHeight)
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        glHandler?.post {
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
            if (hasUploadedTexture) drawGlFrame()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        ++curlGeneration
        wakePending.set(false)
        cancelPendingGlAction()
        surfaceReady = false
        isCurling = false
        textureUpdated = null
        val lost = onSurfaceLost
        onSurfaceLost = null
        lost?.invoke()
        val thread = glThread
        val handler = glHandler
        glThread = null
        glHandler = null
        if (handler != null && thread != null) {
            val released = java.util.concurrent.CountDownLatch(1)
            pendingRelease = released
            handler.post {
                try {
                    releaseGlOnThread()
                    surface.release()
                } finally {
                    released.countDown()
                    thread.quitSafely()
                }
            }
            return false
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        if (!surfaceReady) {
            // Consume the initial transparent frame before arming a snapshot.
            surfaceReady = true
            val queued = pendingGlReadyAction
            cancelPendingGlAction()
            queued?.invoke()
            return
        }
        val presented = textureUpdated ?: return
        textureUpdated = null
        presented()
    }

    // ------------------------------------------------------------------
    // EGL14 + GLES20 rendering (GL thread only)
    // ------------------------------------------------------------------

    private fun initGlOnThread(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay === EGL14.EGL_NO_DISPLAY) {
                markGlInitFailed()
                return
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                markGlInitFailed()
                return
            }

            val configAttribs = intArrayOf(
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 0,
                EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0
            ) {
                markGlInitFailed()
                return
            }
            val config = configs[0] ?: run {
                markGlInitFailed()
                return
            }

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE,
            )
            eglContext = EGL14.eglCreateContext(
                eglDisplay,
                config,
                EGL14.EGL_NO_CONTEXT,
                contextAttribs,
                0,
            )
            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay,
                config,
                surfaceTexture,
                surfaceAttribs,
                0,
            )
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                markGlInitFailed()
                return
            }

            shaderProgram = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            if (shaderProgram == 0) {
                markGlInitFailed()
                return
            }

            posLoc = GLES20.glGetAttribLocation(shaderProgram, "aPosition")
            uvLoc = GLES20.glGetAttribLocation(shaderProgram, "aTexCoord")
            texLoc = GLES20.glGetUniformLocation(shaderProgram, "uTexture")
            progLoc = GLES20.glGetUniformLocation(shaderProgram, "uProgress")
            dirLoc = GLES20.glGetUniformLocation(shaderProgram, "uDirection")
            cylLoc = GLES20.glGetUniformLocation(shaderProgram, "uCylinderX")
            paperLoc = GLES20.glGetUniformLocation(shaderProgram, "uPaperColor")
            lightLoc = GLES20.glGetUniformLocation(shaderProgram, "uLight")
            pixelLoc = GLES20.glGetUniformLocation(shaderProgram, "uPixelX")
            radiusLoc = GLES20.glGetUniformLocation(shaderProgram, "uRadius")
            normalLoc = GLES20.glGetUniformLocation(shaderProgram, "uNormal")
            anchorLoc = GLES20.glGetUniformLocation(shaderProgram, "uAnchor")
            slopeLoc = GLES20.glGetUniformLocation(shaderProgram, "uSlope")
            aspectLoc = GLES20.glGetUniformLocation(shaderProgram, "uAspect")

            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            pageTextureId = texIds[0]
            uploadedTexWidth = 0
            uploadedTexHeight = 0
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pageTextureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            glChoreographer = Choreographer.getInstance()
            vsyncScheduled = false

            GLES20.glViewport(0, 0, width, height)
            // Premultiplied alpha output for clean TextureView compositing
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            glInitFailed = false
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize OpenGL ES 2.0 page curl", t)
            markGlInitFailed()
        }
    }

    private fun markGlInitFailed() {
        surfaceReady = false
        glInitFailed = true
        post {
            val fallback = pendingGlFallbackAction
            cancelPendingGlAction()
            fallback?.invoke()
        }
    }

    private fun uploadSnapshotOnGlThread(bitmap: Bitmap) {
        hasUploadedTexture = false
        if (bitmap.isRecycled || pageTextureId == 0) return
        try {
            synchronized(bitmap) {
                if (bitmap.isRecycled) return
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pageTextureId)
                if (uploadedTexWidth == bitmap.width && uploadedTexHeight == bitmap.height) {
                    GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
                } else {
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
                    uploadedTexWidth = bitmap.width
                    uploadedTexHeight = bitmap.height
                }
                hasUploadedTexture = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to upload page snapshot texture", t)
            hasUploadedTexture = false
        }
    }

    private fun trackBend(previous: Float, seconds: Float) {
        flex.advance(1f - kotlin.math.exp(-12f * renderProgress), 34f, seconds)
        val speed = (abs(renderProgress - previous) / seconds).coerceAtMost(8f)
        bendSpeed += (speed - bendSpeed) * (1f - kotlin.math.exp(-seconds / .055f))
    }

    private fun drawGlFrame() {
        if (!surfaceReady || eglDisplay === EGL14.EGL_NO_DISPLAY || eglSurface === EGL14.EGL_NO_SURFACE) {
            return
        }
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        // The full-screen quad writes every pixel, including the transparent region.
        if (!hasUploadedTexture || shaderProgram == 0) {
            clearGlBufferOnGlThread()
            return
        }

        GLES20.glUseProgram(shaderProgram)

        val p = renderProgress.coerceIn(0f, 1f)
        val radius = curlRadius(bendSpeed)
        val cylAxis = computePageCurlCylinderAxis(p, radius)
        val aspect = surfaceWidth.toFloat() / surfaceHeight.coerceAtLeast(1).toFloat()

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pageTextureId)
        GLES20.glUniform1i(texLoc, 0)
        GLES20.glUniform1f(progLoc, p)
        GLES20.glUniform1f(dirLoc, renderDirection)
        sheet.solve(grabX, origin, pinX, pinY, aspect, radius, p, grip, flex.position)
        GLES20.glUniform1f(cylLoc, sheet.axis)
        GLES20.glUniform1f(radiusLoc, sheet.radius)
        GLES20.glUniform1f(slopeLoc, sheet.curvature)
        GLES20.glUniform2f(normalLoc, sheet.nx, sheet.ny)
        GLES20.glUniform2f(anchorLoc, sheet.anchorX, sheet.anchorY)
        GLES20.glUniform1f(pixelLoc, 1f / surfaceWidth.coerceAtLeast(1))
        GLES20.glUniform3f(paperLoc, paperColorR, paperColorG, paperColorB)
        val lightness = .213f * paperColorR + .715f * paperColorG + .072f * paperColorB
        GLES20.glUniform1f(lightLoc, lightness)
        if (aspectLoc >= 0) {
            GLES20.glUniform1f(aspectLoc, aspect)
        }

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    private fun releaseGlOnThread() {
        try {
            glChoreographer?.removeFrameCallback(vsyncFrameCallback)
            glChoreographer = null
            vsyncScheduled = false
            animOnComplete = null
            renderMode = CurlRenderMode.IDLE
            if (pageTextureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(pageTextureId), 0)
                pageTextureId = 0
            }
            uploadedTexWidth = 0
            uploadedTexHeight = 0
            if (shaderProgram != 0) {
                GLES20.glDeleteProgram(shaderProgram)
                shaderProgram = 0
            }
            posLoc = -1
            uvLoc = -1
            texLoc = -1
            progLoc = -1
            dirLoc = -1
            cylLoc = -1
            paperLoc = -1
            lightLoc = -1
            aspectLoc = -1
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT,
                )
                if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error releasing EGL resources", t)
        }
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        if (vs == 0) return 0
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (fs == 0) {
            GLES20.glDeleteShader(vs)
            return 0
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private companion object {
        const val TAG = "OpenGLPageCurl"

        private val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vUv;
            void main() {
                vUv = aTexCoord;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """.trimIndent()

        /**
         * 3D cylindrical page-curl fragment shader.
         * Outputs premultiplied RGBA so transparent uncovered regions + physically attached theme-tinted shadow
         * composite smoothly over the live next page underneath.
         */
        private val FRAGMENT_SHADER = """
            precision highp float;
            uniform sampler2D uTexture;
            uniform float uProgress;
            uniform float uDirection;
            uniform float uCylinderX;
            uniform vec3 uPaperColor;
            uniform float uLight;
            uniform float uPixelX;
            uniform float uAspect;
            varying vec2 vUv;

            const float PI = 3.14159265;
            uniform float uRadius;
            uniform float uSlope;
            uniform vec2 uNormal;
            uniform vec2 uAnchor;

            vec2 mapUv(float localS, float y) {
                float sx = clamp(localS, 0.0, 1.0);
                float realX = (uDirection > 0.0) ? sx : (1.0 - sx);
                return vec2(realX, clamp(y, 0.0, 1.0));
            }

            vec4 castShadowColor(float distFromEdge, float strength, float heightFactor) {
                float px = max(distFromEdge, 0.0) / uPixelX;
                // The contact core stays attached while the soft lobe spreads with lift.
                float core = 0.30 * exp(-px / mix(7.0, 28.0, heightFactor));
                float penumbra = 0.14 * exp(-px / mix(24.0, 102.0, heightFactor));
                float alpha = (core + penumbra) * strength;
                return vec4(uPaperColor * 0.075 * alpha, alpha);
            }

            void main() {
                if (uProgress <= 0.0) {
                    gl_FragColor = vec4(texture2D(uTexture, vUv).rgb, 1.0);
                    return;
                }
                // Invert each strip along its physical pull direction. Tangential
                // distance is preserved, so the pinned strip passes through the touch.
                vec2 point = vec2(uDirection > 0.0 ? vUv.x : 1.0 - vUv.x, vUv.y / uAspect);
                vec2 n = uNormal;
                float lx = dot(point, n);
                float across = dot(point - uAnchor, vec2(-n.y, n.x));
                float falloff = across * across / (0.28 + across * across);
                float cylX = uCylinderX + uSlope * falloff;
                float R = uRadius * (1.0 - 0.55 * uSlope * falloff);
                // Clip against the top/bottom as well as the outer page edge.
                float toX = (1.0 - point.x) / max(n.x, 0.000001);
                float toY = (n.y > 0.0 ? 1.0 / uAspect - point.y : point.y) / max(abs(n.y), 0.000001);
                float end = lx + min(toX, toY);
                if (cylX >= end) {
                    gl_FragColor = texture2D(uTexture, vUv);
                    return;
                }

                // Exact C1-continuous rightmost physical boundary of the curled paper sheet
                float halfPiArc = 0.5 * PI * R;
                float fed = max(end - cylX, 0.0);
                float paperRightEdgeX = fed < halfPiArc ? cylX + R * sin(fed / R) : cylX + R;

                // Project the same sheet onto both receivers. Until it folds back
                // the free edge IS the silhouette and there is no contact shadow.
                float angle = min(fed / R, PI);
                float freeEdge = fed <= halfPiArc ? paperRightEdgeX :
                    (fed < PI * R ? cylX + R * sin(angle) : cylX - (fed - PI * R));
                float aa = 2.0 * uPixelX;
                // sin(angle/2) is proportional to the square root of lift height.
                float lift = 1.0 - exp(-5.0 * sin(0.5 * angle));
                float strength = lift * (1.0 - smoothstep(0.94, 1.0, uProgress));
                float heightFactor = clamp(R * (1.0 - cos(angle)) / 0.276, 0.0, 1.0);
                vec4 shadow = vec4(0.0);
                if (lx > paperRightEdgeX - aa) {
                    shadow = castShadowColor(lx - paperRightEdgeX, strength, heightFactor);
                }
                if (lx > paperRightEdgeX) {
                    gl_FragColor = shadow;
                    return;
                }
                float coverage = 1.0 - smoothstep(0.0, aa, fed)
                    * smoothstep(paperRightEdgeX - aa, paperRightEdgeX, lx);
                float contactPx = max(freeEdge - lx, 0.0) / (uPixelX * mix(0.55, 1.15, heightFactor));
                float contact = strength * smoothstep(0.0, aa, paperRightEdgeX - freeEdge)
                    * (0.22 * exp(-contactPx / 26.0) + 0.06 * exp(-contactPx / 98.0));

                // Both mappings meet at theta = 0 on the cylinder axis.
                float axisDist = lx - cylX;
                float flatDist = max(-axisDist, 0.0);
                float sinTheta = clamp(axisDist / R, 0.0, 1.0);
                float theta = asin(sinTheta);
                float frontS = cylX + R * theta - flatDist;
                vec2 frontUV = point + n * (frontS - lx);
                vec3 front = texture2D(uTexture, mapUv(frontUV.x, frontUV.y * uAspect)).rgb;
                float crease = 1.0 - 0.07 * exp(-flatDist / (60.0 * uPixelX))
                    * lift * (1.0 - smoothstep(0.0, 0.25, sinTheta));
                float shade = 0.84 + 0.16 * cos(theta);
                float reflection = mix(0.32, 1.0, uLight);
                float sheen = 0.045 * reflection * sinTheta * sinTheta * sinTheta;
                vec3 lit = (front * shade + vec3(sheen))
                    * crease * (1.0 - contact);

                // Blend over the projected free edge, including while it is on the arc.
                float edgeDist = lx - freeEdge;
                if (edgeDist > 0.0) {
                    float backS = cylX + R * (PI - theta) + flatDist;
                    vec2 backUV = point + n * (backS - lx);
                    vec3 tex = texture2D(uTexture, mapUv(backUV.x, backUV.y * uAspect)).rgb;
                    // backS decreases across the flap, mirroring ink exactly once.
                    float transmission = mix(0.055, 0.145, uLight) * (1.0 - 0.5 * sinTheta);
                    vec3 paperBack = mix(uPaperColor, tex, transmission);
                    float flatShade = 0.90 + 0.10 * exp(-flatDist * 8.5);
                    float arcShade = 0.72 + 0.28 * sinTheta;
                    float diffuse = mix(flatShade, arcShade, smoothstep(0.0, 0.24, sinTheta));
                    float spec = 0.11 * pow(sin(theta * 0.85), 5.0);
                    float rim = 0.09 * (1.0 - smoothstep(0.0, 9.0 * uPixelX, edgeDist));
                    vec3 back = clamp(paperBack * diffuse + vec3((spec + rim) * reflection), 0.0, 1.0);
                    lit = mix(lit, back, smoothstep(0.0, aa, edgeDist));
                }
                gl_FragColor = mix(shadow, vec4(lit, 1.0), coverage);
            }
        """.trimIndent()
    }
}
