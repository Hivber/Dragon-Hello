package com.hivber.dragonhello

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Portrait arcade fish-shooter. Fixed-size entity pools keep the frame loop allocation-light.
 * Fish art: Kenney Fish Pack, CC0 1.0; see assets/fishing/ASSET_LICENSE.txt.
 */
class FishingGameView(
    context: Context,
    initialCoins: Int,
    private val random: (Int) -> Int,
    private val onCoinsChanged: (Int) -> Unit,
    private val onExit: () -> Unit
) : View(context) {
    private data class FishType(val bitmap: Bitmap, val speed: Float, val reward: Int, val hp: Int, val scale: Float, val special: Boolean = false)
    private class Fish {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var radius = 20f
        var hp = 1
        var maxHp = 1
        var reward = 1
        var type = 0
        var phase = 0f
        var hitFlash = 0f
        var special = false
    }
    private class Shot {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var damage = 1
        var life = 0f
    }
    private class Bubble(var x: Float, var y: Float, var radius: Float, var speed: Float, var drift: Float)
    private class Particle {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var radius = 2f
        var life = 0f
        var maxLife = 0.35f
        var color = Color.WHITE
    }
    private class Popup {
        var active = false
        var label = ""
        var x = 0f
        var y = 0f
        var life = 0f
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val cannonPath = Path()
    private val fish = Array(28) { Fish() }
    private val shots = Array(20) { Shot() }
    private val popups = Array(12) { Popup() }
    private val particles = Array(72) { Particle() }
    private val bubbles = Array(16) { i ->
        Bubble(0f, 0f, dp(2f + (i % 4) * 1.4f), dp(16f + (i % 5) * 8f), dp((i % 3 - 1) * 4f))
    }
    private val fishTypes = ArrayList<FishType>()
    private val fishOutlines = ArrayList<Bitmap?>()
    private val seaweedExtras = ArrayList<Bitmap>()
    private var seaweed: Bitmap? = null
    private var seaweedAlt: Bitmap? = null
    private var rock: Bitmap? = null
    private var rockAlt: Bitmap? = null
    private var bubbleBitmap: Bitmap? = null
    private var bubbleAlt: Bitmap? = null
    private var bubbleExtra: Bitmap? = null
    private var coins = initialCoins
    private var kills = 0
    private var wave = 1
    private var power = 1
    private var targetX = 0f
    private var targetY = 0f
    private var firing = false
    private var controlTouch = false
    private var fireCooldown = 0f
    private var cannonFlash = 0f
    private var spawnCooldown = 0.2f
    private var elapsed = 0f
    private var lastFrameNs = 0L
    private var attached = false
    private var gameOver = false
    private val fireCost = 2
    private val fireInterval = 0.19f
    private val backgroundTop = Color.rgb(5, 36, 72)
    private val backgroundBottom = Color.rgb(4, 112, 145)

    init {
        fun load(name: String): Bitmap? = try {
            context.assets.open("fishing/$name.png").use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) { null }

        val fishNames = arrayOf("fish_blue", "fish_green", "fish_orange", "fish_red", "fish_pink", "fish_brown", "fish_grey", "fish_grey_long_a", "fish_grey_long_b")
        val speeds = floatArrayOf(74f, 96f, 82f, 112f, 66f, 58f, 48f, 42f, 50f)
        val rewards = intArrayOf(8, 12, 15, 20, 28, 35, 55, 90, 72)
        val health = intArrayOf(1, 1, 1, 2, 2, 2, 3, 4, 3)
        val scales = floatArrayOf(0.72f, 0.82f, 0.78f, 0.9f, 1.0f, 1.08f, 1.25f, 1.42f, 1.34f)
        for (i in fishNames.indices) {
            val bitmap = load(fishNames[i]) ?: continue
            fishTypes.add(FishType(bitmap, dp(speeds[i]), rewards[i], health[i], scales[i]))
        }
        val outlineNames = arrayOf("fish_blue_outline", "fish_green_outline", "fish_orange_outline", "fish_red_outline", "fish_pink_outline", "", "", "", "")
        for (name in outlineNames) fishOutlines.add(if (name.isEmpty()) null else load(name))
        if (fishTypes.size >= 5) {
            fishTypes.add(FishType(fishTypes[4].bitmap, dp(52f), 300, 10, 1.55f, true))
        }
        seaweed = load("background_seaweed_a")
        seaweedAlt = load("background_seaweed_c")
        for (name in arrayOf("background_seaweed_b", "background_seaweed_d", "background_seaweed_e", "background_seaweed_f", "background_seaweed_g", "background_seaweed_h")) {
            load(name)?.let { seaweedExtras.add(it) }
        }
        rock = load("rock_a")
        rockAlt = load("rock_b")
        bubbleBitmap = load("bubble_a")
        bubbleAlt = load("bubble_b")
        bubbleExtra = load("bubble_c")
        for (i in bubbles.indices) {
            bubbles[i].x = dp(18f + (i * 47 % 320))
            bubbles[i].y = dp(40f + (i * 83 % 650))
        }
        targetX = dp(180f)
        targetY = dp(220f)
        isFocusable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        lastFrameNs = 0L
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        attached = false
        firing = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.nanoTime()
        val dt = if (lastFrameNs == 0L) 0f else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameNs = now
        update(dt, w, h)
        drawScene(canvas, w, h)
        if (attached) postInvalidateOnAnimation()
    }

    private fun update(dt: Float, w: Float, h: Float) {
        elapsed += dt
        if (dt <= 0f) return
        for (b in bubbles) {
            b.y -= b.speed * dt
            b.x += sin(elapsed * 1.3f + b.drift) * dp(4f) * dt
            if (b.y < dp(30f)) {
                b.y = h - dp(100f) - (random(100).toFloat() / 100f) * h * 0.45f
                b.x = random(max(1, w.toInt())).toFloat()
            }
        }
        spawnCooldown -= dt
        if (spawnCooldown <= 0f && !gameOver) {
            spawnFish(w, h)
            spawnCooldown = max(0.38f, 0.95f - wave * 0.035f) + random(70) / 100f
        }
        fireCooldown -= dt
        cannonFlash = max(0f, cannonFlash - dt)
        if (firing && fireCooldown <= 0f && !gameOver) fireShot(w, h)
        for (f in fish) {
            if (!f.active) continue
            f.x += f.vx * dt
            f.y += f.vy * dt + sin(elapsed * 1.7f + f.phase) * dp(8f) * dt
            f.hitFlash = max(0f, f.hitFlash - dt)
            if (f.x < -dp(150f) || f.x > w + dp(150f)) f.active = false
        }
        for (p in particles) {
            if (!p.active) continue
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += dp(90f) * dt
            p.vx *= 0.985f
            p.life -= dt
            if (p.life <= 0f) p.active = false
        }
        for (p in popups) {
            if (!p.active) continue
            p.y -= dp(34f) * dt
            p.life -= dt
            if (p.life <= 0f) p.active = false
        }
        for (s in shots) {
            if (!s.active) continue
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.life += dt
            if (s.life > 1.6f || s.x < -dp(30f) || s.x > w + dp(30f) || s.y < -dp(30f) || s.y > h + dp(30f)) {
                s.active = false
                continue
            }
            for (f in fish) {
                if (!f.active) continue
                val dx = f.x - s.x
                val dy = f.y - s.y
                val rr = f.radius + dp(8f)
                if (dx * dx + dy * dy <= rr * rr) {
                    s.active = false
                    f.hp -= s.damage
                    f.hitFlash = 0.16f
                    spawnParticles(f.x, f.y, 7, Color.rgb(120, 235, 255))
                    if (f.hp <= 0) {
                        f.active = false
                        spawnParticles(f.x, f.y, 22, Color.rgb(255, 219, 125))
                        coins += f.reward
                        spawnPopup(if (f.special) "宝藏鱼 +${f.reward}" else "+${f.reward}", f.x, f.y)
                        kills++
                        wave = 1 + kills / 12
                        onCoinsChanged(coins)
                    }
                    break
                }
            }
        }
    }

    private fun spawnParticles(x: Float, y: Float, count: Int, baseColor: Int) {
        for (i in 0 until count) {
            val p = particles.firstOrNull { !it.active } ?: break
            val angle = random(628) / 100f
            val speed = dp(38f + random(150))
            p.active = true
            p.x = x
            p.y = y
            p.vx = cos(angle.toDouble()).toFloat() * speed
            p.vy = sin(angle.toDouble()).toFloat() * speed
            p.radius = dp(1.5f + random(35) / 10f)
            p.life = 0.22f + random(30) / 100f
            p.maxLife = p.life
            p.color = if (random(4) == 0) Color.WHITE else baseColor
        }
    }

    private fun spawnPopup(label: String, x: Float, y: Float) {
        val popup = popups.firstOrNull { !it.active } ?: popups[0]
        popup.active = true
        popup.label = label
        popup.x = x
        popup.y = y
        popup.life = 0.85f
    }

    private fun spawnFish(w: Float, h: Float) {
        if (fishTypes.isEmpty()) return
        val slot = fish.firstOrNull { !it.active } ?: return
        val tierRoll = random(100)
        val specialIndex = fishTypes.indexOfLast { it.special }
        val normalCount = if (specialIndex >= 0) specialIndex else fishTypes.size
        val typeIndex = when {
            specialIndex >= 0 && tierRoll < 2 -> specialIndex
            tierRoll < 38 -> random(min(3, normalCount))
            tierRoll < 72 -> min(normalCount - 1, 3 + random(2))
            tierRoll < 94 -> min(normalCount - 1, 5 + random(3))
            else -> random(normalCount)
        }
        val type = fishTypes[typeIndex]
        val fromLeft = random(2) == 0
        val size = dp(64f) * type.scale
        slot.active = true
        slot.x = if (fromLeft) -size else w + size
        slot.y = dp(95f) + random(max(1, (h * 0.60f).toInt())).toFloat()
        slot.vx = (if (fromLeft) 1f else -1f) * (type.speed * (0.78f + random(45) / 100f))
        slot.vy = (random(30) - 15f) * dp(0.5f)
        slot.radius = size * 0.34f
        slot.hp = type.hp
        slot.maxHp = type.hp
        slot.reward = type.reward
        slot.type = typeIndex
        slot.special = type.special
        slot.phase = random(628) / 100f
        slot.hitFlash = 0f
    }

    private fun fireShot(w: Float, h: Float) {
        val shotCost = fireCost * power
        if (coins < shotCost) {
            firing = false
            gameOver = true
            return
        }
        val slot = shots.firstOrNull { !it.active } ?: return
        val originX = w * 0.5f
        val originY = h - dp(74f)
        var dx = targetX - originX
        var dy = targetY - originY
        val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        dx /= length
        dy /= length
        slot.active = true
        slot.x = originX + dx * dp(42f)
        slot.y = originY + dy * dp(42f)
        val velocity = dp(680f)
        slot.vx = dx * velocity
        slot.vy = dy * velocity
        slot.damage = power
        slot.life = 0f
        cannonFlash = 0.11f
        spawnParticles(originX + dx * dp(48f), originY + dy * dp(48f), 5, Color.rgb(255, 214, 112))
        coins -= shotCost
        onCoinsChanged(coins)
        fireCooldown = fireInterval
    }

    private fun drawScene(canvas: Canvas, w: Float, h: Float) {
        // Deep-ocean arcade presentation with layered reef silhouettes.
        paint.shader = LinearGradient(0f, 0f, 0f, h,
            intArrayOf(Color.rgb(2, 12, 39), Color.rgb(3, 38, 83), Color.rgb(0, 83, 116), Color.rgb(1, 26, 53)),
            floatArrayOf(0f, 0.34f, 0.76f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        for (i in 0..6) {
            val x = w * (i / 6f) + sin(elapsed * 0.22f + i * 1.7f) * dp(16f)
            paint.color = Color.argb(15 + (i % 3) * 3, 91, 207, 255)
            val ray = Path().apply {
                moveTo(x - dp(12f), 0f); lineTo(x + dp(13f), 0f)
                lineTo(x + dp(76f), h * 0.68f); lineTo(x + dp(28f), h * 0.72f); close()
            }
            canvas.drawPath(ray, paint)
        }
        for (i in 0..4) {
            val y = h * (0.18f + i * 0.105f) + sin(elapsed * 0.45f + i) * dp(7f)
            paint.color = Color.argb(10, 120, 222, 255)
            paint.strokeWidth = dp(2f)
            canvas.drawLine(w * 0.08f, y, w * 0.92f, y + dp(8f), paint)
        }
        val farReef = Path().apply {
            moveTo(0f, h * 0.79f)
            cubicTo(w * 0.12f, h * 0.70f, w * 0.19f, h * 0.76f, w * 0.29f, h * 0.82f)
            cubicTo(w * 0.42f, h * 0.74f, w * 0.56f, h * 0.76f, w * 0.66f, h * 0.83f)
            cubicTo(w * 0.80f, h * 0.72f, w * 0.91f, h * 0.75f, w, h * 0.81f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        paint.shader = LinearGradient(0f, h * 0.73f, 0f, h,
            intArrayOf(Color.rgb(5, 75, 101), Color.rgb(2, 39, 61)), Shader.TileMode.CLAMP)
        canvas.drawPath(farReef, paint)
        paint.shader = null

        cannonPath.reset()
        cannonPath.moveTo(0f, h - dp(108f))
        cannonPath.cubicTo(w * 0.18f, h - dp(148f), w * 0.30f, h - dp(112f), w * 0.48f, h - dp(126f))
        cannonPath.cubicTo(w * 0.68f, h - dp(146f), w * 0.84f, h - dp(100f), w, h - dp(132f))
        cannonPath.lineTo(w, h); cannonPath.lineTo(0f, h); cannonPath.close()
        paint.shader = LinearGradient(0f, h - dp(150f), 0f, h,
            intArrayOf(Color.rgb(35, 103, 119), Color.rgb(13, 58, 75), Color.rgb(4, 28, 47)),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(cannonPath, paint)
        paint.shader = null
        paint.color = Color.argb(95, 91, 210, 224)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        canvas.drawPath(cannonPath, paint)
        paint.style = Paint.Style.FILL

        drawBitmap(canvas, rock, w * 0.03f, h - dp(112f), dp(84f), dp(58f), 0.94f)
        drawBitmap(canvas, rockAlt, w * 0.78f, h - dp(98f), dp(76f), dp(52f), 0.92f)
        drawBitmap(canvas, seaweed, dp(0f), h - dp(220f), dp(90f), dp(142f), 0.90f)
        drawBitmap(canvas, seaweedAlt, w * 0.17f, h - dp(174f), dp(66f), dp(112f), 0.72f)
        drawBitmap(canvas, seaweed, w - dp(88f), h - dp(210f), dp(84f), dp(134f), 0.88f)
        drawBitmap(canvas, seaweedAlt, w * 0.70f, h - dp(168f), dp(62f), dp(106f), 0.72f)
        for (i in seaweedExtras.indices) {
            val x = w * (0.05f + i * 0.145f)
            val size = dp(42f + (i % 3) * 9f)
            drawBitmap(canvas, seaweedExtras[i], x, h - dp(112f) - size, size, size, 0.52f)
        }

        for (i in bubbles.indices) {
            val b = bubbles[i]
            val bmp = when (i % 3) { 0 -> bubbleBitmap; 1 -> bubbleAlt; else -> bubbleExtra }
            if (bmp != null) {
                val d = b.radius * 3.2f
                drawBitmap(canvas, bmp, b.x - d / 2f, b.y - d / 2f, d, d, 0.48f)
            } else {
                paint.color = Color.argb(85, 180, 242, 255)
                canvas.drawCircle(b.x, b.y, b.radius, paint)
            }
        }
        for (f in fish) if (f.active) drawFish(canvas, f)
        for (p in particles) if (p.active) {
            val alpha = (255f * (p.life / p.maxLife).coerceIn(0f, 1f)).toInt()
            paint.color = (p.color and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawCircle(p.x, p.y, p.radius * (0.45f + p.life / p.maxLife * 0.55f), paint)
        }
        for (p in popups) if (p.active) {
            paint.color = Color.argb((p.life / 0.85f * 255f).toInt().coerceIn(0, 255), 255, 226, 133)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(17f)
            paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
            canvas.drawText(p.label, p.x, p.y, paint)
        }
        for (s in shots) if (s.active) {
            paint.color = Color.argb(85, 255, 196, 70)
            paint.strokeWidth = dp(4f)
            canvas.drawLine(s.x - s.vx * 0.025f, s.y - s.vy * 0.025f, s.x, s.y, paint)
            paint.color = Color.argb(80, 255, 196, 70)
            canvas.drawCircle(s.x, s.y, dp(13f), paint)
            paint.color = Color.rgb(255, 238, 156)
            canvas.drawCircle(s.x, s.y, dp(5f), paint)
        }
        if (firing && !gameOver) {
            paint.color = Color.argb(175, 255, 239, 185)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.3f)
            canvas.drawCircle(targetX, targetY, dp(12f), paint)
            canvas.drawLine(targetX - dp(20f), targetY, targetX - dp(7f), targetY, paint)
            canvas.drawLine(targetX + dp(7f), targetY, targetX + dp(20f), targetY, paint)
            canvas.drawLine(targetX, targetY - dp(20f), targetX, targetY - dp(7f), paint)
            canvas.drawLine(targetX, targetY + dp(7f), targetX, targetY + dp(20f), paint)
            paint.style = Paint.Style.FILL
        }
        drawCannon(canvas, w, h)
        drawHud(canvas, w, h)
    }

    private fun drawFish(canvas: Canvas, f: Fish) {
        val bmp = fishTypes[f.type].bitmap
        val scale = fishTypes[f.type].scale
        val fishWidth = dp(66f) * scale
        val aspect = if (bmp.height > 0) bmp.height.toFloat() / bmp.width.toFloat() else 0.72f
        val fishHeight = fishWidth * aspect
        if (f.special) {
            val pulse = sin(elapsed * 4f) * dp(4f)
            paint.color = Color.argb(42, 255, 190, 55)
            canvas.drawCircle(f.x, f.y, fishWidth * 0.76f + pulse, paint)
            paint.color = Color.argb(190, 255, 213, 106)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2f)
            canvas.drawCircle(f.x, f.y, fishWidth * 0.68f + pulse, paint)
            paint.style = Paint.Style.FILL
        }
        canvas.save()
        if (f.vx < 0f) canvas.scale(-1f, 1f, f.x, f.y)
        canvas.rotate(sin(elapsed * 5.8f + f.phase) * 2.0f, f.x, f.y)
        paint.color = Color.argb(72, 0, 8, 24)
        rect.set(f.x - fishWidth * 0.48f + dp(2f), f.y - fishHeight * 0.42f + dp(4f),
            f.x + fishWidth * 0.48f + dp(2f), f.y + fishHeight * 0.42f + dp(4f))
        canvas.drawOval(rect, paint)
        rect.set(f.x - fishWidth * 0.5f, f.y - fishHeight * 0.5f,
            f.x + fishWidth * 0.5f, f.y + fishHeight * 0.5f)
        paint.alpha = if (f.hitFlash > 0f) 255 else 250
        canvas.drawBitmap(bmp, null, rect, paint)
        if (f.hitFlash > 0f) {
            paint.color = Color.argb(95, 255, 255, 255)
            canvas.drawOval(rect, paint)
        }
        paint.alpha = 255
        canvas.restore()
        if (f.special) {
            paint.color = Color.rgb(255, 225, 139)
            paint.textSize = dp(12f)
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
            canvas.drawText("TREASURE", f.x, f.y - fishHeight * 0.62f, paint)
        }
        if (f.maxHp > 1) {
            val barW = fishWidth * 0.72f
            val y = f.y + fishHeight * 0.48f
            paint.color = Color.argb(205, 1, 11, 28)
            canvas.drawRect(f.x - barW / 2f, y, f.x + barW / 2f, y + dp(5f), paint)
            paint.color = Color.rgb(255, 193, 69)
            canvas.drawRect(f.x - barW / 2f, y, f.x - barW / 2f + barW * f.hp / f.maxHp, y + dp(5f), paint)
        }
    }

    private fun drawCannon(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h - dp(66f)
        val angle = atan2(targetY - cy, targetX - cx)
        canvas.save()
        canvas.rotate(angle * 180f / PI.toFloat() + 90f, cx, cy)
        paint.color = Color.argb(110, 0, 0, 0)
        canvas.drawOval(cx - dp(43f), cy - dp(18f), cx + dp(43f), cy + dp(18f), paint)
        paint.shader = LinearGradient(cx - dp(22f), cy - dp(62f), cx + dp(22f), cy,
            intArrayOf(Color.rgb(15, 27, 43), Color.rgb(84, 113, 132), Color.rgb(23, 38, 54)), Shader.TileMode.CLAMP)
        cannonPath.reset()
        cannonPath.moveTo(cx - dp(19f), cy + dp(10f))
        cannonPath.lineTo(cx - dp(15f), cy - dp(70f))
        cannonPath.lineTo(cx - dp(11f), cy - dp(82f))
        cannonPath.lineTo(cx + dp(11f), cy - dp(82f))
        cannonPath.lineTo(cx + dp(15f), cy - dp(70f))
        cannonPath.lineTo(cx + dp(19f), cy + dp(10f))
        cannonPath.close()
        canvas.drawPath(cannonPath, paint)
        paint.shader = null
        paint.color = Color.rgb(11, 21, 34)
        rect.set(cx - dp(13f), cy - dp(84f), cx + dp(13f), cy - dp(70f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(195, 151, 67)
        rect.set(cx - dp(15f), cy - dp(72f), cx + dp(15f), cy - dp(65f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(32, 52, 69)
        rect.set(cx - dp(23f), cy - dp(8f), cx + dp(23f), cy + dp(12f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(217, 173, 86)
        rect.set(cx - dp(26f), cy - dp(15f), cx + dp(26f), cy - dp(5f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(55, 77, 92)
        canvas.drawCircle(cx, cy, dp(17f), paint)
        paint.color = Color.rgb(185, 139, 57)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(3f)
        canvas.drawCircle(cx, cy, dp(17f), paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(18, 33, 49)
        canvas.drawCircle(cx, cy, dp(9f), paint)
        if (cannonFlash > 0f) {
            val strength = (cannonFlash / 0.11f).coerceIn(0f, 1f)
            paint.color = Color.argb((220f * strength).toInt(), 255, 238, 178)
            canvas.drawCircle(cx, cy - dp(84f), dp(8f + 7f * strength), paint)
            paint.color = Color.argb((115f * strength).toInt(), 255, 158, 48)
            canvas.drawCircle(cx, cy - dp(84f), dp(16f + 10f * strength), paint)
        }
        canvas.restore()
    }

    private fun drawHud(canvas: Canvas, w: Float, h: Float) {
        paint.color = Color.argb(218, 2, 12, 31)
        rect.set(dp(8f), dp(8f), w - dp(8f), dp(58f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(190, 145, 63)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(255, 215, 124)
        paint.textSize = dp(19f)
        paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("◈ $coins", dp(20f), dp(36f), paint)
        paint.color = Color.rgb(157, 209, 235)
        paint.textSize = dp(11f)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("HITS $kills   /   WAVE $wave", w - dp(18f), dp(34f), paint)

        paint.color = Color.argb(218, 2, 12, 31)
        rect.set(dp(8f), dp(68f), dp(70f), dp(108f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(190, 145, 63)
        paint.style = Paint.Style.STROKE
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = dp(11f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("BACK", dp(39f), dp(91f), paint)

        val panelTop = h - dp(126f)
        paint.color = Color.argb(226, 2, 12, 31)
        rect.set(dp(8f), panelTop, w - dp(8f), h - dp(8f))
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(190, 145, 63)
        paint.style = Paint.Style.STROKE
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL

        val buttonY = h - dp(91f)
        rect.set(dp(18f), buttonY - dp(22f), dp(66f), buttonY + dp(12f))
        paint.color = Color.rgb(26, 50, 72)
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(220, 176, 88)
        paint.style = Paint.Style.STROKE
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textSize = dp(21f)
        canvas.drawText("−", dp(42f), buttonY + dp(3f), paint)

        rect.set(w - dp(66f), buttonY - dp(22f), w - dp(18f), buttonY + dp(12f))
        paint.color = Color.rgb(26, 50, 72)
        canvas.drawRect(rect, paint)
        paint.color = Color.rgb(220, 176, 88)
        paint.style = Paint.Style.STROKE
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawText("+", w - dp(42f), buttonY + dp(3f), paint)

        paint.color = Color.rgb(255, 218, 132)
        paint.textSize = dp(14f)
        paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
        canvas.drawText("CANNON POWER  $power / 4", w / 2f, h - dp(100f), paint)
        paint.color = Color.rgb(184, 211, 228)
        paint.textSize = dp(10f)
        paint.typeface = android.graphics.Typeface.DEFAULT
        canvas.drawText("HOLD TO FIRE  ·  ${fireCost * power} COINS / SHOT", w / 2f, h - dp(22f), paint)

        if (gameOver) {
            paint.color = Color.argb(226, 1, 7, 22)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.color = Color.rgb(255, 213, 120)
            paint.textSize = dp(27f)
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("COINS DEPLETED", w / 2f, h * 0.43f, paint)
            paint.color = Color.WHITE
            paint.textSize = dp(13f)
            canvas.drawText("RETURN TO LOBBY TO RESET DEMO COINS", w / 2f, h * 0.48f, paint)
            paint.color = Color.rgb(139, 91, 38)
            rect.set(w * 0.24f, h * 0.52f, w * 0.76f, h * 0.59f)
            canvas.drawRect(rect, paint)
            paint.color = Color.rgb(255, 232, 177)
            paint.style = Paint.Style.STROKE
            canvas.drawRect(rect, paint)
            paint.style = Paint.Style.FILL
            paint.textSize = dp(15f)
            canvas.drawText("BACK TO LOBBY", w / 2f, h * 0.565f, paint)
        }
    }

    private fun drawBitmap(canvas: Canvas, bitmap: Bitmap?, x: Float, y: Float, width: Float, height: Float, alpha: Float) {
        if (bitmap == null) return
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        rect.set(x, y, x + width, y + height)
        canvas.drawBitmap(bitmap, null, rect, paint)
        paint.alpha = 255
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                if (gameOver) return true
                if (event.actionMasked == MotionEvent.ACTION_DOWN && y in dp(66f)..dp(112f) && x < dp(82f)) {
                    onExit()
                    return true
                }
                if (event.actionMasked == MotionEvent.ACTION_DOWN && y > height - dp(138f)) {
                    controlTouch = true
                    if (x < dp(95f)) power = max(1, power - 1)
                    else if (x > width - dp(95f)) power = min(4, power + 1)
                    invalidate()
                    return true
                }
                if (controlTouch) return true
                targetX = x
                targetY = y.coerceAtMost(height - dp(150f))
                firing = true
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                controlTouch = false
                if (gameOver && y > height * 0.50f && y < height * 0.64f) onExit()
                firing = false
                return true
            }
        }
        return true
    }
}
