/*
 * Pinchy: two-finger zoom. GPL-3.0, same as the rest of the app.
 */

package me.zhanghai.android.files.ui

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Turns a pinch into a zoom factor between [MIN_ZOOM] and [MAX_ZOOM], where 1 is the normal size.
 * Feed it every touch event, starting with the first finger down.
 */
class PinchZoomDetector(
    context: Context,
    private val getZoom: () -> Float,
    private val onZoom: (Float) -> Unit,
    private val clampZoom: (Float) -> Float = { it.coerceIn(MIN_ZOOM, MAX_ZOOM) },
    private val onZoomEnd: (Float) -> Unit
) : ScaleGestureDetector.SimpleOnScaleGestureListener() {
    private val detector = ScaleGestureDetector(context, this).apply {
        // Otherwise double tap and drag would zoom too.
        isQuickScaleEnabled = false
    }

    // Kept unrounded across the gesture, so that many small steps add up.
    private var zoom = 1f

    fun onTouchEvent(event: MotionEvent) {
        detector.onTouchEvent(event)
    }

    override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
        zoom = clampZoom(getZoom())
        return true
    }

    override fun onScale(detector: ScaleGestureDetector): Boolean {
        zoom = clampZoom(zoom * detector.scaleFactor)
        onZoom(zoom)
        return true
    }

    override fun onScaleEnd(detector: ScaleGestureDetector) {
        // Stick to the normal size when close to it, so that it is easy to get back to.
        onZoomEnd(if (abs(zoom - 1f) < SNAP_RANGE) 1f else zoom)
    }

    companion object {
        const val MIN_ZOOM = 0.65f
        const val MAX_ZOOM = 2.5f
        private const val SNAP_RANGE = 0.06f
    }
}

/** Gives two-finger gestures on a [RecyclerView] to a [PinchZoomDetector]. */
class PinchZoomItemTouchListener(
    private val detector: PinchZoomDetector
) : RecyclerView.OnItemTouchListener {
    override fun onInterceptTouchEvent(recyclerView: RecyclerView, event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        if (event.pointerCount < 2) {
            return false
        }
        // Keep pull to refresh and the drawer from taking over the gesture.
        recyclerView.parent.requestDisallowInterceptTouchEvent(true)
        return true
    }

    override fun onTouchEvent(recyclerView: RecyclerView, event: MotionEvent) {
        detector.onTouchEvent(event)
    }

    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
}
