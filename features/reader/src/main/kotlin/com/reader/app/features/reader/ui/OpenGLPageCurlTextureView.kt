package com.reader.app.features.reader.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.animation.PathInterpolator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI

internal fun computePageCurlCylinderAxis(progress: Float, radius: Float = 0.115f): Float {
    val t = progress.coerceIn(0f, 1f)
    val startAxis = 1.0f
    val endAxis = -(0.5f * PI.toFloat() * radius) - 0.08f
    return startAxis + (endAxis - startAxis) * t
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
    private var renderDirection = 1f
    @Volatile
    private var paperColorR = 0.925f
    @Volatile
    private var paperColorG = 0.902f
    @Volatile
    private var paperColorB = 0.847f
    @Volatile
    private var hasUploadedTexture = false

    private var activeAnimator: ValueAnimator? = null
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

    private val curlInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    // EGL / GLES20 state owned exclusively by glThread
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var shaderProgram = 0
    private var pageTextureId = 0
    private var uploadedTexWidth = 0
    private var uploadedTexHeight = 0

    // Cached GLES20 attribute & uniform locations (glThread only)
    private var posLoc = -1
    private var uvLoc = -1
    private var texLoc = -1
    private var progLoc = -1
    private var dirLoc = -1
    private var cylLoc = -1
    private var paperLoc = -1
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

    private val drawFrameRunnable = Runnable { drawGlFrame() }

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

    /**
     * Starts an interactive finger-dragged curl. Uploads [snapshot] to GLES20 texture once,
     * swaps the initial opaque `progress = 0f` frame onto screen, and then invokes
     * [onReadyToAdvanceUnderneath] on the UI thread so the underlying reader advances cleanly
     * behind the opaque snapshot with zero flicker.
     */
    fun beginInteractiveCurl(
        snapshot: Bitmap,
        forward: Boolean,
        initialProgress: Float = 0.01f,
        recycleSnapshotAfterUpload: Boolean = false,
        onReadyToAdvanceUnderneath: () -> Unit,
    ) {
        activeAnimator?.cancel()
        activeAnimator = null
        cancelPendingGlAction()

        val startCurl: (Handler) -> Unit = { handler ->
            isCurling = true
            renderDirection = if (forward) 1f else -1f
            renderProgress = 0f

            handler.post {
                uploadSnapshotOnGlThread(snapshot, recycleSnapshotAfterUpload)
                drawGlFrame()
                post {
                    onReadyToAdvanceUnderneath()
                    updateCurlProgress(initialProgress)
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
            if (surfaceReady && readyHandler != null) {
                startCurl(readyHandler)
            } else {
                if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                onReadyToAdvanceUnderneath()
            }
        }
        pendingGlFallbackAction = {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            onReadyToAdvanceUnderneath()
        }
        postDelayed(pendingFallbackRunnable, 120L)
    }

    fun updateCurlProgress(progress: Float) {
        if (!isCurling) return
        renderProgress = progress.coerceIn(0f, 1f)
        val handler = glHandler ?: return
        handler.removeCallbacks(drawFrameRunnable)
        handler.post(drawFrameRunnable)
    }

    fun settleInteractiveCurl(
        completeTurn: Boolean,
        onSettled: (completed: Boolean) -> Unit,
    ) {
        if (!isCurling) {
            onSettled(completeTurn)
            return
        }
        activeAnimator?.cancel()
        val start = renderProgress.coerceIn(0f, 1f)
        val target = if (completeTurn) 1f else 0f
        val distance = kotlin.math.abs(target - start)
        val durationMs = (150L + (distance * 210f).toLong()).coerceIn(120L, 330L)

        activeAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = durationMs
            interpolator = curlInterpolator
            addUpdateListener { anim ->
                updateCurlProgress(anim.animatedValue as Float)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    activeAnimator = null
                    onSettled(completeTurn)
                    clearOverlay()
                }
            })
            start()
        }
    }

    /**
     * Performs a full animated page-curl turn (for edge taps or quick flicks).
     */
    fun performAnimatedCurl(
        snapshot: Bitmap,
        forward: Boolean,
        recycleSnapshotAfterUpload: Boolean = false,
        onReadyToAdvanceUnderneath: () -> Unit,
        onFinished: () -> Unit = {},
    ) {
        activeAnimator?.cancel()
        activeAnimator = null
        cancelPendingGlAction()

        val startCurl: (Handler) -> Unit = { handler ->
            isCurling = true
            renderDirection = if (forward) 1f else -1f
            renderProgress = 0f

            handler.post {
                uploadSnapshotOnGlThread(snapshot, recycleSnapshotAfterUpload)
                drawGlFrame()
                post {
                    onReadyToAdvanceUnderneath()
                    activeAnimator = ValueAnimator.ofFloat(0.0f, 1f).apply {
                        duration = 340L
                        interpolator = curlInterpolator
                        addUpdateListener { anim ->
                            updateCurlProgress(anim.animatedValue as Float)
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                activeAnimator = null
                                clearOverlay()
                                onFinished()
                            }
                        })
                        start()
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
            onFinished()
            return
        }

        pendingGlReadyAction = {
            val readyHandler = glHandler
            if (surfaceReady && readyHandler != null) {
                startCurl(readyHandler)
            } else {
                if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
                onReadyToAdvanceUnderneath()
                onFinished()
            }
        }
        pendingGlFallbackAction = {
            if (recycleSnapshotAfterUpload && !snapshot.isRecycled) snapshot.recycle()
            onReadyToAdvanceUnderneath()
            onFinished()
        }
        postDelayed(pendingFallbackRunnable, 120L)
    }

    private fun clearOverlay() {
        isCurling = false
        hasUploadedTexture = false
        renderProgress = 0f
        glHandler?.post {
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY && eglSurface !== EGL14.EGL_NO_SURFACE) {
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            }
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
        activeAnimator?.cancel()
        activeAnimator = null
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
        GLES20.glUniform3f(paperLoc, paperColorR, paperColorG, paperColorB)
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
         * Outputs premultiplied RGBA so transparent uncovered regions + soft forest shadow (#101A15)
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
            varying vec2 vUv;

            const float PI = 3.14159265;
            const float R = 0.115;
            const vec3 SHADOW_RGB = vec3(0.0627, 0.1020, 0.0824);

            vec2 mapUv(float localS, float y) {
                float sx = clamp(localS, 0.0, 1.0);
                float realX = (uDirection > 0.0) ? sx : (1.0 - sx);
                return vec2(realX, clamp(y, 0.0, 1.0));
            }

            vec4 castShadowColor(float distFromCrest) {
                float fadeIn = smoothstep(0.0, 0.05, uProgress);
                float fadeOut = smoothstep(1.0, 0.88, uProgress);
                float alpha = 0.38 * exp(-max(distFromCrest, 0.0) * 14.0) * fadeIn * fadeOut;
                return vec4(SHADOW_RGB * alpha, alpha);
            }

            void main() {
                float lx = (uDirection > 0.0) ? vUv.x : (1.0 - vUv.x);
                // Gentle diagonal organic paper taper scaled for portrait/landscape aspect
                float tiltMag = 0.048 * clamp(uAspect / 0.56, 0.7, 1.4);
                float tilt = tiltMag * (vUv.y - 0.5) * sin(uProgress * PI);
                float cylX = uCylinderX + tilt;

                // 1) Uncovered next-page region behind the rolling cylinder
                if (lx > cylX + R) {
                    gl_FragColor = castShadowColor(lx - (cylX + R));
                    return;
                }

                // 2) Cylinder arc region: (cylX, cylX + R]
                if (lx > cylX) {
                    float sinTheta = clamp((lx - cylX) / R, 0.0, 1.0);
                    float theta = asin(sinTheta);
                    float crestEdgeAA = 1.0 - smoothstep((cylX + R) - 0.003, cylX + R, lx);

                    // Upper-half backside wrapping over cylinder crest
                    float sUpper = cylX + R * (PI - theta);
                    if (sUpper <= 1.0) {
                        vec3 tex = texture2D(uTexture, mapUv(sUpper, vUv.y)).rgb;
                        vec3 paperBack = mix(tex, uPaperColor, 0.85);
                        float diffuse = 0.76 + 0.24 * sin(theta);
                        float spec = 0.13 * pow(sinTheta, 5.0);
                        vec3 lit = clamp(paperBack * diffuse + vec3(spec), 0.0, 1.0);
                        vec4 shadow = castShadowColor(0.0);
                        gl_FragColor = mix(shadow, vec4(lit, 1.0), crestEdgeAA);
                        return;
                    }

                    // Lower-half front sheet lifting onto the cylinder
                    float sLower = cylX + R * theta;
                    if (sLower <= 1.0) {
                        vec3 tex = texture2D(uTexture, mapUv(sLower, vUv.y)).rgb;
                        float shade = 0.87 + 0.13 * cos(theta);
                        vec4 shadow = castShadowColor(0.0);
                        gl_FragColor = mix(shadow, vec4(tex * shade, 1.0), crestEdgeAA);
                        return;
                    }

                    gl_FragColor = castShadowColor(lx - cylX);
                    return;
                }

                // 3) Region ahead of cylinder axis (lx <= cylX):
                // Check if the folded-over backside flap reaches this pixel
                float sBack = 2.0 * cylX + PI * R - lx;
                if (sBack <= 1.0) {
                    vec3 tex = texture2D(uTexture, mapUv(sBack, vUv.y)).rgb;
                    vec3 paperBack = mix(tex, uPaperColor, 0.87);
                    float foldDist = cylX - lx;
                    float edgeDist = 1.0 - sBack;
                    float shade = 0.92 + 0.08 * exp(-foldDist * 9.0);
                    float paperRim = 0.08 * (1.0 - smoothstep(0.0, 0.008, edgeDist));
                    vec3 lit = clamp(paperBack * shade + vec3(paperRim), 0.0, 1.0);
                    vec3 frontUnder = texture2D(uTexture, mapUv(lx, vUv.y)).rgb * 0.80;
                    float flapAA = smoothstep(0.0, 0.003, edgeDist);
                    gl_FragColor = vec4(mix(frontUnder, lit, flapAA), 1.0);
                    return;
                }

                // Otherwise flat uncurled front sheet (with soft crease shadow from flap trailing edge)
                vec3 front = texture2D(uTexture, mapUv(lx, vUv.y)).rgb;
                float flapTrailingX = 2.0 * cylX + PI * R - 1.0;
                float ao = 1.0;
                if (lx < flapTrailingX) {
                    float d = flapTrailingX - lx;
                    ao = 1.0 - 0.22 * exp(-d * 28.0) * smoothstep(0.0, 0.05, uProgress);
                }
                float preCrease = 1.0 - 0.06 * exp(-max(cylX - lx, 0.0) * 18.0) * smoothstep(0.0, 0.08, uProgress);
                gl_FragColor = vec4(front * ao * preCrease, 1.0);
            }
        """.trimIndent()
    }
}
