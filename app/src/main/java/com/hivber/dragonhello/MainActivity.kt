package com.hivber.dragonhello

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private external fun nativeRandom(bound: Int): Int
    private var coins = 1000
    private lateinit var balance: TextView
    private lateinit var status: TextView
    companion object { init { System.loadLibrary("dragoncore") } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        coins = getPreferences(MODE_PRIVATE).getInt("coins", 1000)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 24)
            setBackgroundColor(Color.rgb(16, 13, 29))
        }
        fun text(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            setPadding(8, 14, 8, 14)
        }
        root.addView(text("DRAGON  •  ARCADE", 26f, Color.rgb(255, 204, 92)))
        balance = text("", 19f, Color.rgb(255, 220, 130)); root.addView(balance)
        root.addView(text("离线娱乐 · 虚拟金币 · 不涉及真钱", 13f, Color.LTGRAY))
        status = text("选择一种玩法开始体验", 16f); root.addView(status)
        addMode(root, "🎰 电子老虎机", 0)
        addMode(root, "🐠 捕鱼挑战", 1)
        addMode(root, "🎡 幸运转盘", 2)
        root.addView(Button(this).apply {
            text = "重置演示金币"
            setOnClickListener { coins = 1000; save(); status.text = "演示金币已重置" }
        })
        setContentView(root)
        refresh()
    }
    private fun addMode(root: LinearLayout, title: String, mode: Int) {
        root.addView(Button(this).apply {
            text = title; textSize = 18f; setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(111, 62, 153))
            setOnClickListener { play(mode) }
        }, LinearLayout.LayoutParams(-1, 66).apply { setMargins(0, 12, 0, 4) })
    }
    private fun play(mode: Int) {
        val cost = if (mode == 1) 10 else 20
        if (coins < cost) { status.text = "金币不足，请重置演示金币"; return }
        coins -= cost
        val roll = nativeRandom(1000)
        val reward = when (mode) {
            0 -> when { roll < 12 -> 500; roll < 90 -> 100; roll < 260 -> 35; else -> 0 }
            1 -> when { roll < 8 -> 300; roll < 160 -> 35; roll < 500 -> 12; else -> 0 }
            else -> when { roll < 5 -> 800; roll < 55 -> 200; roll < 250 -> 60; roll < 600 -> 25; else -> 0 }
        }
        coins += reward
        status.text = when (mode) {
            0 -> "老虎机结算：${if (reward > 0) "中奖" else "未中奖"}  +$reward"
            1 -> "捕鱼结算：获得虚拟金币 $reward"
            else -> "幸运转盘：抽中 $reward 虚拟金币"
        }
        save()
    }
    private fun save() { getPreferences(MODE_PRIVATE).edit().putInt("coins", coins).apply(); refresh() }
    private fun refresh() { balance.text = "金币余额：$coins" }
}
