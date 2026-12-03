package com.example.snake

import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import kotlin.random.Random

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 20, 30)
        window.navigationBarColor = Color.rgb(15, 20, 30)
        setContentView(SnakeView(this))
    }
}

private class SnakeView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private val cells = 20
    private var snake = mutableListOf( Point(10,10), Point(9,10), Point(8,10) )
    private var dx = 1
    private var dy = 0
    private var nextDx = 1
    private var nextDy = 0
    private var food = Point(14,10)
    private var score = 0
    private var over = false
    private var lastMove = 0L
    private var downX = 0f
    private var downY = 0f
    private data class Point(val x:Int,val y:Int)
    private val tick = object : Runnable {
        override fun run() {
            if (!over && System.currentTimeMillis()-lastMove > 145) {
                step()
                lastMove = System.currentTimeMillis()
                invalidate()
            }
            handler.postDelayed(this, 35)
        }
    }
    init { handler.post(tick) }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.rgb(15,20,30))
        val boardSize = minOf(width.toFloat(), height.toFloat()*0.72f)
        val cell = boardSize / cells
        val left = (width-boardSize)/2f
        val top = (height-boardSize)/2f + 35f
        paint.color = Color.WHITE; paint.textSize = 52f; paint.textAlign = Paint.Align.CENTER
        c.drawText("ЗМЕЙКА", width/2f, top-65f, paint)
        paint.textSize = 34f
        c.drawText("Счёт: $score", width/2f, top-20f, paint)
        paint.color = Color.rgb(29,39,53)
        c.drawRoundRect(RectF(left,top,left+boardSize,top+boardSize),18f,18f,paint)
        paint.color = Color.rgb(245,75,85)
        c.drawCircle(left+(food.x+.5f)*cell,top+(food.y+.5f)*cell,cell*.38f,paint)
        snake.forEachIndexed { i,p ->
            paint.color = if(i==0) Color.rgb(100,230,130) else Color.rgb(45,180,100)
            c.drawRoundRect(RectF(left+p.x*cell+2,top+p.y*cell+2,left+(p.x+1)*cell-2,top+(p.y+1)*cell-2),8f,8f,paint)
        }
        if(over) {
            paint.color = Color.WHITE; paint.textSize=42f
            c.drawText("Игра окончена",width/2f,top+boardSize/2f,paint)
            paint.textSize=27f
            c.drawText("Нажми, чтобы начать заново",width/2f,top+boardSize/2f+48f,paint)
        } else {
            paint.color = Color.LTGRAY; paint.textSize=25f
            c.drawText("Управление: свайпы",width/2f,top+boardSize+55f,paint)
        }
    }
    private fun step() {
        dx=nextDx; dy=nextDy
        val head=snake.first()
        val n=Point(head.x+dx,head.y+dy)
        val eating=n==food
        if(n.x !in 0 until cells || n.y !in 0 until cells || snake.dropLast(if(eating) 0 else 1).contains(n)) { over=true; return }
        snake.add(0,n)
        if(eating) {
            score+=10
            do { food=Point(Random.nextInt(cells),Random.nextInt(cells)) } while(snake.contains(food))
        } else snake.removeAt(snake.lastIndex)
    }
    private fun restart() {
        snake=mutableListOf(Point(10,10),Point(9,10),Point(8,10))
        dx=1;dy=0;nextDx=1;nextDy=0;score=0;over=false
        food=Point(14,10);lastMove=System.currentTimeMillis();invalidate()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when(e.action) {
            MotionEvent.ACTION_DOWN -> { downX=e.x;downY=e.y;return true }
            MotionEvent.ACTION_UP -> {
                val x=e.x-downX; val y=e.y-downY
                if(over || (kotlin.math.abs(x)<25 && kotlin.math.abs(y)<25)) { restart();return true }
                if(kotlin.math.abs(x)>kotlin.math.abs(y)) {
                    if(x>0 && dx!=-1){nextDx=1;nextDy=0}
                    else if(x<0 && dx!=1){nextDx=-1;nextDy=0}
                } else {
                    if(y>0 && dy!=-1){nextDx=0;nextDy=1}
                    else if(y<0 && dy!=1){nextDx=0;nextDy=-1}
                }
                return true
            }
        }
        return true
    }
    override fun onDetachedFromWindow() { handler.removeCallbacks(tick); super.onDetachedFromWindow() }
}
