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
import android.view.animation.PathInterpolator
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

    private val curlInterpolator = PathInterpolator(0.20f, 0.92f, 0.32f, 1.0f)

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
    private var aspectLoc = -1
    private var pixelLoc = -1
    private var touchYLoc = -1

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

    private val ensureVsyncRunnable = Runnable {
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
        when (renderMode) {
            CurlRenderMode.IDLE -> return

            CurlRenderMode.INTERACTIVE -> {
                val target = targetInteractiveProgress.coerceIn(0f, 1f)
                val diff = target - renderProgress
                renderProgress = if (abs(diff) < 0.0015f) {
                    target
                } else {
                    renderProgress + diff * 0.68f
                }
                drawGlFrame()
                if (abs(target - renderProgress) >= 0.0015f) {
                    scheduleVsyncOnGlThread()
                }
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
                val eased = curlInterpolator.getInterpolation(rawT)
                renderProgress = (animStartProgress + (animTargetProgress - animStartProgress) * eased)
                    .coerceIn(0f, 1f)
                if (rawT >= 1f) {
                    val completion = animOnComplete
                    animOnComplete = null
                    clearGlBufferOnGlThread()
                    completion?.invoke()
                } else {
                    drawGlFrame()
                    scheduleVsyncOnGlThread()
                }
            }
        }
    }

    /**
     * Starts an interactive finger-dragged curl. Uploads [snapshot] to GLES20 texture once,
     * swaps the initial opaque `progress = 0f` frame onto screen, and then invokes
     * [onReadyToAdvanceUnderneath] on the UI thread so the underlying reader advances cleanly
     * behind the opaque snapshot with zero flicker.
     */
    fun beginInteractiveCurl(
        snapshot: Bitmap,
        forward: Boolean,
        initialProgress: Float = 0.005f,
        touchYFraction: Float = 0.58f,
        recycleSnapshotAfterUpload: Boolean = false,
        onReadyToAdvanceUnderneath: () -> Unit,
    ) {
        cancelPendingGlAction()
        val gen = ++curlGeneration

        val startCurl: (Handler) -> Unit = { handler ->
            isCurling = true
            renderDirection = if (forward) 1f else -1f
            renderTouchY = touchYFraction.coerceIn(0.15f, 0.85f)
            renderProgress = 0f
            targetInteractiveProgress = initialProgress.coerceIn(0.003f, 0.985f)

            handler.post {
                if (curlGeneration != gen) {
                    if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                    return@post
                }
                uploadSnapshotOnGlThread(snapshot, recycleSnapshotAfterUpload)
                renderMode = CurlRenderMode.INTERACTIVE
                animOnComplete = null
                drawGlFrame()
                post uiPost@{
                    if (curlGeneration != gen) return@uiPost
                    onReadyToAdvanceUnderneath()
                    postOnAnimation {
                        if (curlGeneration != gen || !isCurling) return@postOnAnimation
                        glHandler?.post {
                            if (curlGeneration == gen && renderMode == CurlRenderMode.INTERACTIVE) {
                                scheduleVsyncOnGlThread()
                            }
                        }
                    }
                }
            }
        }

        val handler = glHandler
        if (surfaceReady && handler != null) {
            startCurl(handler)
            return
        }

        if (!isAttachedToWindow || glInitFailed) {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            onReadyToAdvanceUnderneath()
            return
        }

        // Queue while GL context initialization completes on the first frames after attach
        pendingGlReadyAction = {
            val readyHandler = glHandler
            if (curlGeneration == gen && surfaceReady && readyHandler != null) {
                startCurl(readyHandler)
            } else {
                if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                if (curlGeneration == gen) onReadyToAdvanceUnderneath()
            }
        }
        pendingGlFallbackAction = {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            if (curlGeneration == gen) onReadyToAdvanceUnderneath()
        }
        postDelayed(pendingFallbackRunnable, 120L)
    }

    fun updateCurlProgress(progress: Float, touchYFraction: Float = renderTouchY) {
        if (!isCurling) return
        targetInteractiveProgress = progress.coerceIn(0.003f, 0.985f)
        renderTouchY = touchYFraction.coerceIn(0.15f, 0.85f)
        val handler = glHandler ?: return
        handler.removeCallbacks(ensureVsyncRunnable)
        handler.post(ensureVsyncRunnable)
    }

    fun settleInteractiveCurl(
        completeTurn: Boolean,
        onSettled: (completed: Boolean) -> Unit,
    ) {
        if (!isCurling) {
            onSettled(completeTurn)
            return
        }
        val gen = ++curlGeneration
        val start = renderProgress.coerceIn(0f, 1f)
        val target = if (completeTurn) 1f else 0f
        val distance = abs(target - start)
        val durationMs = (135L + (distance * 195f).toLong()).coerceIn(110L, 300L)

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
            animStartProgress = start
            animTargetProgress = target
            animStartTimeNs = 0L
            animDurationNs = durationMs * 1_000_000L
            animGeneration = gen
            animOnComplete = {
                post {
                    if (curlGeneration == gen) {
                        isCurling = false
                    }
                    onSettled(completeTurn)
                }
            }
            scheduleVsyncOnGlThread()
        }
    }

    /**
     * Performs a full animated page-curl turn (for edge taps or quick flicks).
     */
    fun performAnimatedCurl(
        snapshot: Bitmap,
        forward: Boolean,
        touchYFraction: Float = 0.58f,
        recycleSnapshotAfterUpload: Boolean = false,
        onReadyToAdvanceUnderneath: () -> Unit,
        onFinished: () -> Unit = {},
    ) {
        cancelPendingGlAction()
        val gen = ++curlGeneration

        val startCurl: (Handler) -> Unit = { handler ->
            isCurling = true
            renderDirection = if (forward) 1f else -1f
            renderTouchY = touchYFraction.coerceIn(0.15f, 0.85f)
            renderProgress = 0f

            handler.post {
                if (curlGeneration != gen) {
                    if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                    return@post
                }
                uploadSnapshotOnGlThread(snapshot, recycleSnapshotAfterUpload)
                renderMode = CurlRenderMode.IDLE
                animOnComplete = null
                drawGlFrame()
                post uiPost@{
                    if (curlGeneration != gen) return@uiPost
                    onReadyToAdvanceUnderneath()
                    postOnAnimation {
                        if (curlGeneration != gen || !isCurling) return@postOnAnimation
                        val activeHandler = glHandler
                        if (!surfaceReady || activeHandler == null) {
                            isCurling = false
                            onFinished()
                            return@postOnAnimation
                        }
                        activeHandler.post glPost@{
                            if (curlGeneration != gen) return@glPost
                            renderMode = CurlRenderMode.ANIMATED
                            animStartProgress = 0f
                            animTargetProgress = 1f
                            animStartTimeNs = 0L
                            animDurationNs = 310_000_000L
                            animGeneration = gen
                            animOnComplete = {
                                post {
                                    if (curlGeneration == gen) {
                                        isCurling = false
                                    }
                                    onFinished()
                                }
                            }
                            scheduleVsyncOnGlThread()
                        }
                    }
                }
            }
        }

        val handler = glHandler
        if (surfaceReady && handler != null) {
            startCurl(handler)
            return
        }

        if (!isAttachedToWindow || glInitFailed) {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            isCurling = false
            onReadyToAdvanceUnderneath()
            onFinished()
            return
        }

        pendingGlReadyAction = {
            val readyHandler = glHandler
            if (curlGeneration == gen && surfaceReady && readyHandler != null) {
                startCurl(readyHandler)
            } else {
                if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                if (curlGeneration == gen) {
                    isCurling = false
                    onReadyToAdvanceUnderneath()
                    onFinished()
                }
            }
        }
        pendingGlFallbackAction = {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            if (curlGeneration == gen) {
                isCurling = false
                onReadyToAdvanceUnderneath()
                onFinished()
            }
        }
        postDelayed(pendingFallbackRunnable, 120L)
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
        handler.post {
            initGlOnThread(surface, surfaceWidth, surfaceHeight)
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        glHandler?.post {
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
            if (isCurling) drawGlFrame()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        ++curlGeneration
        cancelPendingGlAction()
        surfaceReady = false
        isCurling = false
        val thread = glThread
        val handler = glHandler
        glThread = null
        glHandler = null
        if (handler != null && thread != null) {
            handler.post {
                releaseGlOnThread()
                thread.quitSafely()
            }
            return false
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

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
            aspectLoc = GLES20.glGetUniformLocation(shaderProgram, "uAspect")
            pixelLoc = GLES20.glGetUniformLocation(shaderProgram, "uPixelX")
            touchYLoc = GLES20.glGetUniformLocation(shaderProgram, "uTouchY")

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
            surfaceReady = true
            glInitFailed = false

            post {
                val queued = pendingGlReadyAction
                removeCallbacks(pendingFallbackRunnable)
                pendingGlReadyAction = null
                pendingGlFallbackAction = null
                queued?.invoke()
            }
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

    private fun uploadSnapshotOnGlThread(bitmap: Bitmap, recycleAfterUpload: Boolean) {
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
        } finally {
            if (recycleAfterUpload && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun drawGlFrame() {
        if (!surfaceReady || eglDisplay === EGL14.EGL_NO_DISPLAY || eglSurface === EGL14.EGL_NO_SURFACE) {
            return
        }
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        if (!hasUploadedTexture || shaderProgram == 0) {
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            return
        }

        GLES20.glUseProgram(shaderProgram)

        val p = renderProgress.coerceIn(0f, 1f)
        val cylAxis = computePageCurlCylinderAxis(p)
        val aspect = surfaceWidth.toFloat() / surfaceHeight.coerceAtLeast(1).toFloat()

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pageTextureId)
        GLES20.glUniform1i(texLoc, 0)
        GLES20.glUniform1f(progLoc, p)
        GLES20.glUniform1f(dirLoc, renderDirection)
        GLES20.glUniform1f(cylLoc, cylAxis)
        GLES20.glUniform1f(pixelLoc, 1f / surfaceWidth.coerceAtLeast(1))
        GLES20.glUniform3f(paperLoc, paperColorR, paperColorG, paperColorB)
        if (aspectLoc >= 0) {
            GLES20.glUniform1f(aspectLoc, aspect)
        }
        if (touchYLoc >= 0) {
            GLES20.glUniform1f(touchYLoc, renderTouchY)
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
            aspectLoc = -1
            touchYLoc = -1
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
         * Outputs premultiplied RGBA so transparent uncovered regions + physically attached forest shadow (#101A15)
         * composite smoothly over the live next page underneath.
         */
        private val FRAGMENT_SHADER = """
            precision highp float;
            uniform sampler2D uTexture;
            uniform float uProgress;
            uniform float uDirection;
            uniform float uCylinderX;
            uniform vec3 uPaperColor;
            uniform float uAspect;
            uniform float uPixelX;
            uniform float uTouchY;
            varying vec2 vUv;

            const float PI = 3.14159265;
            const float R = 0.115;
            const vec3 SHADOW_RGB = vec3(0.0627, 0.1020, 0.0824);

            vec2 mapUv(float localS, float y) {
                float sx = clamp(localS, 0.0, 1.0);
                float realX = (uDirection > 0.0) ? sx : (1.0 - sx);
                return vec2(realX, clamp(y, 0.0, 1.0));
            }

            vec4 castShadowColor(float distFromEdge, float strength) {
                float px = max(distFromEdge, 0.0) / uPixelX;
                float alpha = (0.30 * exp(-px / 23.5) + 0.14 * exp(-px / 83.0)) * strength;
                return vec4(SHADOW_RGB * alpha, alpha);
            }

            void main() {
                if (uProgress <= 0.0) {
                    gl_FragColor = vec4(texture2D(uTexture, vUv).rgb, 1.0);
                    return;
                }
                float lx = (uDirection > 0.0) ? vUv.x : (1.0 - vUv.x);
                // Organic diagonal paper taper driven by vertical touch/drag origin
                float dragBias = clamp((uTouchY - 0.5) * 2.2, -1.0, 1.0);
                float baseTilt = (abs(dragBias) < 0.12) ? 0.28 : dragBias;
                float tiltMag = 0.068 * clamp(uAspect / 0.56, 0.75, 1.35);
                float tilt = -baseTilt * tiltMag * (vUv.y - 0.5) * sin(uProgress * PI);
                float cylX = uCylinderX + tilt;

                // Exact C1-continuous rightmost physical boundary of the curled paper sheet
                float halfPiArc = 0.5 * PI * R;
                float fed = max(1.0 - cylX, 0.0);
                float paperRightEdgeX = (cylX >= 1.0)
                    ? 1.0
                    : ((fed < halfPiArc) ? (cylX + R * sin(fed / R)) : (cylX + R));

                // Project the same sheet onto both receivers. Until it folds back
                // the free edge IS the silhouette and there is no contact shadow.
                float angle = min(fed / R, PI);
                float freeEdge = fed <= halfPiArc ? paperRightEdgeX :
                    (fed < PI * R ? cylX + R * sin(angle) : cylX - (fed - PI * R));
                float aa = 2.0 * uPixelX;
                // sin(angle/2) is proportional to the square root of lift height.
                float lift = 1.0 - exp(-5.0 * sin(0.5 * angle));
                float strength = lift * smoothstep(-0.045, 0.045, paperRightEdgeX);
                vec4 shadow = castShadowColor(lx - paperRightEdgeX, strength);
                float coverage = 1.0 - lift * smoothstep(paperRightEdgeX - aa, paperRightEdgeX, lx);
                float contactPx = max(freeEdge - lx, 0.0) / uPixelX;
                float contact = strength * smoothstep(0.0, aa, paperRightEdgeX - freeEdge)
                    * (0.22 * exp(-contactPx / 26.0) + 0.06 * exp(-contactPx / 98.0));

                if (lx > paperRightEdgeX) {
                    gl_FragColor = shadow;
                    return;
                }

                // 2) Cylinder arc region: (cylX, paperRightEdgeX]
                if (lx > cylX) {
                    float sinTheta = clamp((lx - cylX) / R, 0.0, 1.0);
                    float theta = asin(sinTheta);

                    // Upper-half backside wrapping over cylinder crest
                    float sUpper = cylX + R * (PI - theta);
                    if (fed >= halfPiArc && sUpper <= 1.0) {
                        vec3 tex = texture2D(uTexture, mapUv(sUpper, vUv.y)).rgb;
                        vec3 paperBack = mix(uPaperColor, tex, 0.13);
                        float diffuse = 0.72 + 0.28 * sin(theta);
                        float spec = 0.11 * pow(sin(theta * 0.85), 5.0);
                        vec3 lit = clamp(paperBack * diffuse + vec3(spec), 0.0, 1.0);
                        gl_FragColor = mix(shadow, vec4(lit, 1.0), coverage);
                        return;
                    }

                    // Lower-half front sheet lifting onto the cylinder
                    float sLower = cylX + R * theta;
                    if (sLower <= 1.0) {
                        vec3 tex = texture2D(uTexture, mapUv(sLower, vUv.y)).rgb;
                        float shade = 0.84 + 0.16 * cos(theta);
                        float graze = 0.04 * pow(sinTheta, 3.0);
                        vec3 lit = clamp(tex * shade + vec3(graze), 0.0, 1.0);
                        gl_FragColor = mix(shadow, vec4(lit * (1.0 - contact), 1.0), coverage);
                        return;
                    }

                    gl_FragColor = shadow;
                    return;
                }

                // 3) Region ahead of cylinder axis (lx <= cylX):
                // Check if the folded-over backside flap reaches this pixel
                float sBack = 2.0 * cylX + PI * R - lx;
                if (sBack <= 1.0) {
                    vec3 tex = texture2D(uTexture, mapUv(sBack, vUv.y)).rgb;
                    vec3 paperBack = mix(uPaperColor, tex, 0.13);
                    float foldDist = cylX - lx;
                    float edgeDist = 1.0 - sBack;
                    float shade = 0.90 + 0.10 * exp(-foldDist * 8.5);
                    float paperRim = 0.09 * (1.0 - smoothstep(0.0, 0.008, edgeDist));
                    vec3 lit = clamp(paperBack * shade + vec3(paperRim), 0.0, 1.0);
                    vec3 frontUnder = texture2D(uTexture, mapUv(lx, vUv.y)).rgb * (1.0 - contact);
                    float flapAA = smoothstep(0.0, aa, edgeDist);
                    gl_FragColor = vec4(mix(frontUnder, lit, flapAA), 1.0);
                    return;
                }

                // Otherwise flat uncurled front sheet (with attached contact shadow under flap trailing edge)
                vec3 front = texture2D(uTexture, mapUv(lx, vUv.y)).rgb;
                float preCrease = 1.0 - 0.07 * exp(-(cylX - lx) / (60.0 * uPixelX)) * lift;
                gl_FragColor = vec4(front * (1.0 - contact) * preCrease, 1.0);
            }
        """.trimIndent()
    }
}
