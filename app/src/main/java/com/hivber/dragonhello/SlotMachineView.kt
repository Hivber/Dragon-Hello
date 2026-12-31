package com.hivber.dragonhello

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Lightweight Canvas-rendered three-reel slot prototype.
 * All game state and virtual-coin settlement remain in the host Activity.
 */
class SlotMachineView(
    context: Context,
    private val onSpinRequested: () -> IntArray?,
    private val onSpinFinished: (IntArray) -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val panel = RectF()
    private val reelRects = Array(3) { RectF() }
    private val symbols = arrayOf("7", "BAR", "◆", "★", "●", "♠")
    private val symbolColors = intArrayOf(
        Color.rgb(255, 210, 74), Color.rgb(255, 255, 255),
        Color.rgb(70, 220, 255), Color.rgb(255, 105, 155),
        Color.rgb(130, 240, 160), Color.rgb(210, 170, 255)
    )
    private var result = intArrayOf(0, 0, 0)
    private var progress = 1f
    private var spinning = false
    private var animationCancelled = false
    private var spinAnimator: ValueAnimator? = null
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        paint.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(Color.rgb(35, 19, 59), Color.rgb(15, 12, 29)),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, dp(18f), dp(18f), paint)
        paint.shader = null

        paint.color = Color.rgb(255, 211, 112)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(23f)
        paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
        canvas.drawText("GOLDEN JACKPOT", w / 2f, dp(38f), paint)

        val gap = dp(9f)
        val side = dp(18f)
        val reelTop = dp(70f)
        val reelHeight = h * 0.43f
        val reelWidth = (w - side * 2f - gap * 2f) / 3f
        for (i in 0..2) {
            val left = side + i * (reelWidth + gap)
            reelRects[i].set(left, reelTop, left + reelWidth, reelTop + reelHeight)
            paint.shader = LinearGradient(0f, reelTop, 0f, reelTop + reelHeight,
                intArrayOf(Color.rgb(255, 244, 210), Color.rgb(224, 196, 151)),
                null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(reelRects[i], dp(8f), dp(8f), paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2f)
            paint.color = Color.rgb(255, 203, 91)
            canvas.drawRoundRect(reelRects[i], dp(8f), dp(8f), paint)
            paint.style = Paint.Style.FILL

            val localProgress = ((progress - i * 0.15f) / (1f - i * 0.15f)).coerceIn(0f, 1f)
            val shown = if (!spinning || localProgress >= 1f) result[i]
                else ((progress * 47f + i * 13f).toInt() % symbols.size)
            paint.color = symbolColors[shown]
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = if (symbols[shown] == "BAR") dp(27f) else dp(48f)
            paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
            canvas.drawText(symbols[shown],
                reelRects[i].centerX(),
                reelRects[i].centerY() - (paint.ascent() + paint.descent()) / 2f,
                paint)
        }

        paint.color = Color.rgb(255, 221, 153)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(14f)
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText("三连相同符号赢取最高奖励", w / 2f, reelTop + reelHeight + dp(30f), paint)

        panel.set(w * 0.16f, h - dp(76f), w * 0.84f, h - dp(19f))
        paint.shader = LinearGradient(panel.left, panel.top, panel.left, panel.bottom,
            intArrayOf(Color.rgb(255, 218, 125), Color.rgb(183, 111, 37)),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(panel, dp(10f), dp(10f), paint)
        paint.shader = null
        paint.color = Color.rgb(54, 27, 36)
        paint.textSize = dp(21f)
        paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
        canvas.drawText(if (spinning) "转  动  中…" else "SPIN  ·  20", panel.centerX(),
            panel.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            if (!spinning && panel.contains(event.x, event.y)) {
                performClick()
                val next = onSpinRequested()
                if (next != null && next.size == 3) startSpin(next)
            }
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun startSpin(next: IntArray) {
        result = next.copyOf()
        spinning = true
        animationCancelled = false
        progress = 0f
        spinAnimator?.cancel()
        spinAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1850L
            interpolator = DecelerateInterpolator(1.35f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    animationCancelled = true
                }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    spinning = false
                    if (!animationCancelled) {
                        progress = 1f
                        invalidate()
                        onSpinFinished(result.copyOf())
                    }
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        spinAnimator?.cancel()
        spinAnimator = null
        super.onDetachedFromWindow()
    }
}
