package com.hivber.dragonhello

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private external fun nativeRandom(bound: Int): Int
    private var coins = 1000
    private lateinit var balance: TextView
    private lateinit var status: TextView

    companion object {
        private const val SLOT_COST = 20
        init { System.loadLibrary("dragoncore") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        coins = getPreferences(MODE_PRIVATE).getInt("coins", 1000)
        showLobby()
    }

    private fun makeText(value: String, size: Float, color: Int = Color.WHITE) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(8, 12, 8, 12)
        }

    private fun newRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(28, 26, 28, 20)
        setBackgroundColor(Color.rgb(16, 13, 29))
    }

    private fun showLobby() {
        val root = newRoot()
        root.addView(makeText("DRAGON  •  ARCADE", 26f, Color.rgb(255, 204, 92)))
        balance = makeText("", 19f, Color.rgb(255, 220, 130))
        root.addView(balance)
        root.addView(makeText("离线娱乐 · 虚拟金币 · 不涉及真钱", 13f, Color.LTGRAY))
        status = makeText("选择一种玩法开始体验", 16f)
        root.addView(status)
        addMode(root, "🐠 捕鱼主玩法", 1)
        addMode(root, "🎰 电子老虎机", 0)
        addMode(root, "🎡 幸运转盘", 2)
        root.addView(Button(this).apply {
            text = "重置演示金币"
            setOnClickListener {
                coins = 1000
                save()
                status.text = "演示金币已重置"
            }
        })
        setContentView(root)
        refresh()
    }

    private fun addMode(root: LinearLayout, title: String, mode: Int) {
        root.addView(Button(this).apply {
            text = title
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(111, 62, 153))
            setOnClickListener {
                when (mode) { 0 -> openSlot(); 1 -> openFishing(); else -> playDemo(mode) }
            }
        }, LinearLayout.LayoutParams(-1, 66).apply {
            setMargins(0, 12, 0, 4)
        })
    }

    private fun openSlot() {
        val root = newRoot()
        root.addView(makeText("电子老虎机", 25f, Color.rgb(255, 204, 92)))
        balance = makeText("", 18f, Color.rgb(255, 220, 130))
        root.addView(balance)
        status = makeText("点击下方 SPIN 开始 · 每次消耗 20 金币", 14f)
        root.addView(status)
        val machine = SlotMachineView(
            this,
            onSpinRequested = {
                if (coins < SLOT_COST) {
                    status.text = "金币不足，请返回大厅重置演示金币"
                    null
                } else {
                    coins -= SLOT_COST
                    save()
                    status.text = "转轴正在旋转…"
                    IntArray(3) { nativeRandom(6) }
                }
            },
            onSpinFinished = { reels ->
                val reward = when {
                    reels.all { it == 0 } -> 500
                    reels[0] == reels[1] && reels[1] == reels[2] -> 150
                    reels[0] == reels[1] || reels[1] == reels[2] || reels[0] == reels[2] -> 35
                    else -> 0
                }
                coins += reward
                save()
                status.text = when {
                    reward == 500 -> "JACKPOT！三枚 7 · 获得 500 金币"
                    reward > 0 -> "中奖！获得 $reward 金币"
                    else -> "未中奖 · 再试一次"
                }
            }
        )
        root.addView(machine, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(390)
        ))
        root.addView(Button(this).apply {
            text = "返回游戏大厅"
            setOnClickListener { showLobby() }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(12)
        })
        setContentView(root)
        refresh()
    }

    private fun openFishing() {
        val game = FishingGameView(
            context = this,
            initialCoins = coins,
            random = { bound -> nativeRandom(bound) },
            onCoinsChanged = { newBalance ->
                coins = newBalance
                getPreferences(MODE_PRIVATE).edit().putInt("coins", coins).apply()
            },
            onExit = { showLobby() }
        )
        setContentView(game)
    }

    private fun playDemo(mode: Int) {
        val cost = 20
        if (coins < cost) {
            status.text = "金币不足，请重置演示金币"
            return
        }
        coins -= cost
        val roll = nativeRandom(1000)
        val reward = if (mode == 1) {
            when {
                roll < 8 -> 300
                roll < 160 -> 35
                roll < 500 -> 12
                else -> 0
            }
        } else {
            when {
                roll < 5 -> 800
                roll < 55 -> 200
                roll < 250 -> 60
                roll < 600 -> 25
                else -> 0
            }
        }
        coins += reward
        status.text = if (mode == 1) {
            "捕鱼演示结算：获得虚拟金币 $reward（场景开发中）"
        } else {
            "转盘演示结算：获得虚拟金币 $reward（转盘动画开发中）"
        }
        save()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun save() {
        getPreferences(MODE_PRIVATE).edit().putInt("coins", coins).apply()
        refresh()
    }

    private fun refresh() {
        if (::balance.isInitialized) balance.text = "金币余额：$coins"
    }

}
