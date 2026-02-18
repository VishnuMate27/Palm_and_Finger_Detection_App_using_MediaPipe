package com.example.aiapplication.ui.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class FingerOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val detectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4CAF50")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }

    private val landmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5722")
        style = Paint.Style.FILL
    }

    private val connectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 48f
        textAlign = Paint.Align.CENTER
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107")
        textSize = 64f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val dimPaint = Paint().apply {
        color = Color.parseColor("#A0000000")
        style = Paint.Style.FILL
    }

    private var landmarks: List<PointF> = emptyList()
    private var imageWidth = 1
    private var imageHeight = 1
    private var isFingerDetected = false
    private var fingerProgress = "1/5"
    private var fingerLabel = "Thumb"
    private var statusText = "Show your finger"
    private var scaleFactor: Float = 1f
    private var offsetX: Float = 0f
    private var offsetY: Float = 0f

    private val handConnections = listOf(
        Pair(0, 1), Pair(1, 2), Pair(2, 3), Pair(3, 4),
        Pair(0, 5), Pair(5, 6), Pair(6, 7), Pair(7, 8),
        Pair(0, 9), Pair(9, 10), Pair(10, 11), Pair(11, 12),
        Pair(0, 13), Pair(13, 14), Pair(14, 15), Pair(15, 16),
        Pair(0, 17), Pair(17, 18), Pair(18, 19), Pair(19, 20),
        Pair(5, 9), Pair(9, 13), Pair(13, 17)
    )

    fun updateLandmarks(points: List<PointF>, detected: Boolean, srcWidth: Int = 1, srcHeight: Int = 1) {
        landmarks = points
        isFingerDetected = detected
        imageWidth = if (srcWidth > 0) srcWidth else 1
        imageHeight = if (srcHeight > 0) srcHeight else 1
        invalidate()
    }

    fun setProgress(progress: String) {
        fingerProgress = progress
        invalidate()
    }

    fun setFingerLabel(label: String) {
        fingerLabel = label
        invalidate()
    }

    fun setStatusText(text: String) {
        statusText = text
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Calculate here where width/height are guaranteed to be valid
        scaleFactor = maxOf(width * 1f / imageWidth, height * 1f / imageHeight)
        offsetX = (width - imageWidth * scaleFactor) / 2f
        offsetY = (height - imageHeight * scaleFactor) / 2f

        val ovalRect = getOvalRect()

        drawDimOverlay(canvas, ovalRect)

        val paint = if (isFingerDetected) detectedPaint else guidePaint
        canvas.drawOval(ovalRect, paint)

        if (!isFingerDetected) {
            drawFingerGuide(canvas, ovalRect)
        }

        if (landmarks.isNotEmpty()) {
            drawLandmarks(canvas)
        }

        canvas.drawText(
            fingerProgress,
            width / 2f,
            ovalRect.top - 60f,
            progressPaint
        )

        canvas.drawText(
            fingerLabel,
            width / 2f,
            ovalRect.top - 10f,
            textPaint
        )

        canvas.drawText(
            statusText,
            width / 2f,
            ovalRect.bottom + 80f,
            textPaint
        )
    }

    private fun scaleX(x: Float): Float {
        return x * scaleFactor + offsetX;
    }

    private fun scaleY(y: Float): Float {
        return y * scaleFactor + offsetY
    }

    private fun getOvalRect(): RectF {
        val centerX = width / 2f
        val centerY = height / 2f
        val ovalWidth = width * 0.5f
        val ovalHeight = height * 0.4f
        return RectF(
            centerX - ovalWidth / 2,
            centerY - ovalHeight / 2,
            centerX + ovalWidth / 2,
            centerY + ovalHeight / 2
        )
    }

    private fun drawDimOverlay(canvas: Canvas, ovalRect: RectF) {
        val path = Path().apply {
            addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
            addOval(ovalRect, Path.Direction.CCW)
        }
        path.fillType = Path.FillType.EVEN_ODD
        canvas.drawPath(path, dimPaint)
    }

    private fun drawFingerGuide(canvas: Canvas, ovalRect: RectF) {
        val fingerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#40FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val cx = ovalRect.centerX()
        val cy = ovalRect.centerY()
        val fingerWidth = ovalRect.width() * 0.2f
        val fingerHeight = ovalRect.height() * 0.6f

        canvas.drawRoundRect(
            cx - fingerWidth / 2, cy - fingerHeight / 2,
            cx + fingerWidth / 2, cy + fingerHeight / 2,
            fingerWidth / 2, fingerWidth / 2,
            fingerPaint
        )
    }

    private fun drawLandmarks(canvas: Canvas) {
        for ((start, end) in handConnections) {
            if (start < landmarks.size && end < landmarks.size) {
                canvas.drawLine(
                    scaleX(landmarks[start].x), scaleY(landmarks[start].y),
                    scaleX(landmarks[end].x), scaleY(landmarks[end].y),
                    connectionPaint
                )
            }
        }

        for (point in landmarks) {
            canvas.drawCircle(scaleX(point.x), scaleY(point.y), 8f, landmarkPaint)
        }
    }
}