package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.overlay.OverlayStateStore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class RedeemAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        OverlayStateStore.setAccessibilityEnabled(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (OverlayStateStore.isOcrWatching.value) {
            onWindowUpdateListener?.invoke()
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        OverlayStateStore.setAccessibilityEnabled(false)
    }

    fun readVisibleUiText(watchRegionNormalized: RectF?): String {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.toFloat().coerceAtLeast(1f)
        val screenH = metrics.heightPixels.toFloat().coerceAtLeast(1f)
        val regionPx = watchRegionNormalized?.let {
            Rect(
                (it.left * screenW).toInt(),
                (it.top * screenH).toInt(),
                (it.right * screenW).toInt(),
                (it.bottom * screenH).toInt()
            )
        }

        val sb = StringBuilder()
        val ownPkg = packageName
        val roots = try {
            val winRoots = windows?.mapNotNull { it.root } ?: emptyList()
            if (winRoots.isNotEmpty()) winRoots else listOfNotNull(rootInActiveWindow)
        } catch (_: Exception) {
            listOfNotNull(rootInActiveWindow)
        }

        for (root in roots) {
            val pkg = root.packageName?.toString()
            if (pkg == ownPkg) continue
            collectNodeText(root, regionPx, sb)
        }
        return sb.toString()
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo,
        regionPx: Rect?,
        out: StringBuilder
    ) {
        val includeNode = if (regionPx == null) {
            true
        } else {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            bounds.isEmpty || Rect.intersects(bounds, regionPx)
        }

        if (includeNode) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let {
                out.append(it).append('\n')
            }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let {
                out.append(it).append('\n')
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            collectNodeText(child, regionPx, out)
        }
    }

    suspend fun captureScreenBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val buffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            var hardwareBitmap: Bitmap? = null
                            val softwareBitmap = try {
                                hardwareBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                                hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (_: Exception) {
                                null
                            } finally {
                                hardwareBitmap?.recycle()
                                buffer.close()
                            }
                            if (cont.isActive) cont.resume(softwareBitmap)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    companion object {
        @Volatile
        var instance: RedeemAccessibilityService? = null
            private set

        @Volatile
        var onWindowUpdateListener: (() -> Unit)? = null

        fun isServiceEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, RedeemAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = ComponentName.unflattenFromString(splitter.next())
                if (component == expected) return true
            }
            return false
        }
    }
}
