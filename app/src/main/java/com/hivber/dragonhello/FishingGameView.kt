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
        paint.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(backgroundTop, backgroundBottom, Color.rgb(2, 49, 86)), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Soft light shafts and water caustics.
        for (i in 0..4) {
            paint.color = Color.argb(16, 120, 226, 255)
            val x = w * (i / 4f) + sin(elapsed * 0.25f + i) * dp(18f)
            canvas.drawOval(x - dp(22f), dp(45f), x + dp(22f), h * 0.72f, paint)
        }
        cannonPath.reset()
        cannonPath.moveTo(0f, h - dp(92f))
        cannonPath.quadTo(w * 0.24f, h - dp(126f), w * 0.50f, h - dp(96f))
        cannonPath.quadTo(w * 0.78f, h - dp(68f), w, h - dp(104f))
        cannonPath.lineTo(w, h)
        cannonPath.lineTo(0f, h)
        cannonPath.close()
        paint.shader = LinearGradient(0f, h - dp(125f), 0f, h,
            intArrayOf(Color.rgb(153, 133, 83), Color.rgb(75, 82, 61), Color.rgb(33, 54, 49)),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(cannonPath, paint)
        paint.shader = null
        drawBitmap(canvas, seaweed, dp(4f), h - dp(196f), dp(92f), dp(150f), 0.95f)
        drawBitmap(canvas, seaweedAlt, w * 0.19f, h - dp(168f), dp(72f), dp(116f), 0.78f)
        drawBitmap(canvas, seaweed, w - dp(100f), h - dp(184f), dp(92f), dp(138f), 0.90f)
        drawBitmap(canvas, seaweedAlt, w * 0.70f, h - dp(158f), dp(66f), dp(108f), 0.76f)
        for (i in seaweedExtras.indices) {
            val x = w * (0.08f + i * 0.145f)
            val size = dp(46f + (i % 3) * 8f)
            drawBitmap(canvas, seaweedExtras[i], x, h - dp(104f) - size, size, size, 0.58f + (i % 2) * 0.08f)
        }
        drawBitmap(canvas, rock, w * 0.28f, h - dp(86f), dp(72f), dp(52f), 0.92f)
        drawBitmap(canvas, rockAlt, w * 0.72f, h - dp(76f), dp(54f), dp(40f), 0.88f)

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
        val size = dp(62f) * scale
        if (f.special) {
            paint.color = Color.argb(58, 255, 210, 74)
            canvas.drawCircle(f.x, f.y, size * 0.68f + sin(elapsed * 4f) * dp(4f), paint)
            paint.color = Color.rgb(255, 211, 92)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2f)
            canvas.drawCircle(f.x, f.y, size * 0.62f + sin(elapsed * 4f) * dp(4f), paint)
            paint.style = Paint.Style.FILL
        }
        canvas.save()
        if (f.vx < 0f) {
            canvas.scale(-1f, 1f, f.x, f.y)
        }
        val swimAngle = sin(elapsed * 7.2f + f.phase) * 3.2f
        canvas.rotate(swimAngle, f.x, f.y)
        val alpha = if (f.hitFlash > 0f) 255 else 245
        paint.alpha = alpha
        rect.set(f.x - size * 0.5f, f.y - size * 0.5f, f.x + size * 0.5f, f.y + size * 0.5f)
        canvas.drawBitmap(bmp, null, rect, paint)
        val outline = fishOutlines.getOrNull(f.type)
        if (f.hitFlash > 0f && outline != null) {
            paint.alpha = 255
            canvas.drawBitmap(outline, null, rect, paint)
        }
        paint.alpha = 255
        canvas.restore()
        if (f.special) {
            paint.color = Color.rgb(255, 226, 133)
            paint.textSize = dp(11f)
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
            canvas.drawText("宝藏鱼", f.x, f.y - size * 0.58f, paint)
        }
        if (f.maxHp > 1) {
            val barW = size * 0.62f
            val y = f.y + size * 0.40f
            paint.color = Color.argb(160, 0, 14, 30)
            canvas.drawRoundRect(f.x - barW / 2f, y, f.x + barW / 2f, y + dp(4f), dp(2f), dp(2f), paint)
            paint.color = Color.rgb(255, 204, 82)
            canvas.drawRoundRect(f.x - barW / 2f, y, f.x - barW / 2f + barW * f.hp / f.maxHp, y + dp(4f), dp(2f), dp(2f), paint)
        }
        if (f.hitFlash > 0f) {
            paint.color = Color.argb(115, 255, 255, 255)
            canvas.drawCircle(f.x, f.y, f.radius * 0.7f, paint)
        }
    }

    private fun drawCannon(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h - dp(70f)
        val angle = atan2(targetY - cy, targetX - cx)
        canvas.save()
        canvas.rotate(angle * 180f / PI.toFloat() + 90f, cx, cy)
        paint.color = Color.rgb(28, 35, 48)
        rect.set(cx - dp(13f), cy - dp(64f), cx + dp(13f), cy + dp(8f))
        canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
        paint.color = Color.rgb(205, 158, 75)
        rect.set(cx - dp(8f), cy - dp(59f), cx + dp(8f), cy - dp(12f))
        canvas.drawRoundRect(rect, dp(4f), dp(4f), paint)
        paint.color = Color.rgb(239, 196, 104)
        canvas.drawCircle(cx, cy, dp(25f), paint)
        paint.color = Color.rgb(73, 48, 40)
        canvas.drawCircle(cx, cy, dp(16f), paint)
        if (cannonFlash > 0f) {
            val strength = (cannonFlash / 0.11f).coerceIn(0f, 1f)
            paint.color = Color.argb((210f * strength).toInt(), 255, 226, 139)
            canvas.drawCircle(cx, cy - dp(66f), dp(8f + 7f * strength), paint)
            paint.color = Color.argb((110f * strength).toInt(), 255, 169, 64)
            canvas.drawCircle(cx, cy - dp(66f), dp(15f + 9f * strength), paint)
        }
        canvas.restore()
    }

    private fun drawHud(canvas: Canvas, w: Float, h: Float) {
        paint.color = Color.argb(185, 3, 16, 35)
        rect.set(dp(10f), dp(10f), w - dp(10f), dp(60f))
        canvas.drawRoundRect(rect, dp(9f), dp(9f), paint)
        paint.color = Color.rgb(255, 222, 139)
        paint.textSize = dp(18f)
        paint.typeface = android.graphics.Typeface.create("sans-serif-black", 1)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("金币  $coins", dp(22f), dp(42f), paint)
        paint.color = Color.WHITE
        paint.textSize = dp(12f)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("击中 $kills  ·  第 $wave 波", w - dp(22f), dp(40f), paint)

        paint.color = Color.argb(185, 3, 16, 35)
        rect.set(dp(10f), h - dp(132f), dp(84f), h - dp(88f))
        canvas.drawRoundRect(rect, dp(7f), dp(7f), paint)
        rect.set(w - dp(84f), h - dp(132f), w - dp(10f), h - dp(88f))
        canvas.drawRoundRect(rect, dp(7f), dp(7f), paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(22f)
        canvas.drawText("−", dp(47f), h - dp(101f), paint)
        canvas.drawText("+", w - dp(47f), h - dp(101f), paint)
        paint.color = Color.rgb(255, 221, 139)
        paint.textSize = dp(10f)
        canvas.drawText("火力 $power", w / 2f, h - dp(116f), paint)
        paint.color = Color.WHITE
        paint.textSize = dp(11f)
        canvas.drawText("按住屏幕发射 · 单发 ${fireCost * power} 金币", w / 2f, h - dp(18f), paint)

        paint.color = Color.argb(180, 3, 16, 35)
        rect.set(dp(10f), dp(72f), dp(76f), dp(108f))
        canvas.drawRoundRect(rect, dp(7f), dp(7f), paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(12f)
        canvas.drawText("返回", dp(43f), dp(95f), paint)

        if (gameOver) {
            paint.color = Color.argb(205, 2, 10, 24)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.color = Color.rgb(255, 220, 135)
            paint.textSize = dp(26f)
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText("金币不足", w / 2f, h * 0.43f, paint)
            paint.color = Color.WHITE
            paint.textSize = dp(15f)
            canvas.drawText("返回大厅领取演示金币", w / 2f, h * 0.48f, paint)
            paint.color = Color.rgb(193, 135, 63)
            rect.set(w * 0.25f, h * 0.52f, w * 0.75f, h * 0.59f)
            canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
            paint.color = Color.WHITE
            paint.textSize = dp(16f)
            canvas.drawText("返回游戏大厅", w / 2f, h * 0.565f, paint)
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
