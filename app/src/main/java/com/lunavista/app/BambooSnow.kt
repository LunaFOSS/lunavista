package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.withTranslation
import kotlin.random.Random

/** Permanent snow cover. Trace the actual stones and leaves as the grove is built,
 * keeping the snow in their local coordinates through wind and parallax. */
internal class BambooSnow(seed: Int) {
    private val random = Random(seed xor 0x3917)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadows = Path()
    private val horizon = Path().apply {
        moveTo(-600f, 514f)
        for (x in -600..3000 step 180) {
            val height = 8f + 6f * kotlin.math.sin(x * .028f)
            quadTo(x + 90f, 510f - height, x + 180f, 508f)
        }
        lineTo(3180f, 514f)
        close()
    }
    private val drifts = Path()
    private val edges = Path()
    private val flecks = Path()
    private val fallen = Path()
    val sprays = Array(4) { Path() }
    val joints = Path()
    var powder = 0
        private set
    var blue = 0
        private set
    var shade = 0
        private set

    fun light(tone: Illumination) {
        powder = tone(0x98b9ef, 0xffe4ce, 0xfffef8)
        blue = tone(0x5474b4, 0xd8c3d4, 0xcde5fa)
        shade = tone(0x263d7d, 0x7d74a3, 0x87add4)
    }

    // Project tapering shadows from the exact feet of the culms. The same
    // perspective shear moves both the shadows and path with the camera.
    fun shadow(x: Float, y: Float, diameter: Float) {
        val end = x + (x - 1200f) * .185f + 1.9f * diameter
        val w = diameter * .48f
        shadows.moveTo(x-w, y)
        shadows.lineTo(x+w, y)
        shadows.lineTo(end + w * .32f, y + 4.8f * diameter)
        shadows.lineTo(end - w * .66f, y + 4.1f * diameter)
        shadows.close()
    }

    fun ground(c: Canvas, bamboo: Boolean) {
        ink.color = rgb(powder)
        c.drawPath(horizon, ink)
        if (bamboo) {
            ink.color = shade or (67 shl 24)
            c.drawPath(shadows, ink)
        }
    }

    fun step(y: Float, end: Float, left: Float, right: Float, lowerLeft: Float, lowerRight: Float) {
        val h = end - y
        for (dir in -1..1 step 2) {
            val sign = dir.toFloat()
            val a = if (dir < 0) left else right
            val b = if (dir < 0) lowerLeft else lowerRight
            val x = (a + b) * .5f
            val reach = h * sign * (.36f + random.nextFloat() * .86f)
            val wide = h * sign * (1.2f + random.nextFloat())
            // A rounded lip hangs over the paving on the sheltered side.
            drifts.moveTo(a + wide, y)
            drifts.quadTo(a + .4f * wide, y - .44f*h, a - .18f * reach, y - .14f*h)
            drifts.cubicTo(a - reach, y + .08f*h, x - .22f*reach, y + .56f*h, b - .68f*reach, end - .27f*h)
            drifts.quadTo(b - 1.2f * reach, end + .32f*h, b + .16f*wide, end + .21f*h)
            drifts.quadTo(b + 1.4f*wide, end + .05f*h, a + wide, y)
            drifts.close()
            // Leave some stone showing in the middle of the path.
            val tip = b - sign * (lowerRight - lowerLeft) * (.12f + .28f * random.nextFloat())
            edges.moveTo(b, end + .06f*h)
            edges.quadTo((b + tip)*.5f, end - .23f*h, tip, end - .04f*h)
            edges.quadTo((b + tip)*.5f, end + .02f*h, b, end + .09f*h)
            edges.close()
            repeat(5) {
                val u = random.nextFloat()
                val px = a + u * (b-a) - reach * (.52f + random.nextFloat())
                val py = y + u * h
                val r = h * (.03f + .11f * random.nextFloat())
                flecks.addOval(px-r, py-.4f*r, px+r, py+.4f*r, Path.Direction.CW)
            }
            if (h > 9f && random.nextFloat() < .45f) {
                val px = x - .65f * reach
                val py = y + .38f*h
                val dx = sign * h * (.27f + random.nextFloat() * .4f)
                val dy = h * (random.nextFloat() - .5f) * .6f
                fallen.moveTo(px, py)
                fallen.quadTo(px + .3f*dx, py + dy - .11f*h, px + dx, py + dy)
                fallen.quadTo(px + .65f*dx, py + .12f*h, px, py)
                fallen.close()
            }
        }
    }

    fun walk(c: Canvas, leaf: Int) {
        ink.color = rgb(shade)
        c.drawPath(drifts, ink)
        ink.color = rgb(powder)
        c.withTranslation(0f, -2f) { drawPath(drifts, ink) }
        c.drawPath(edges, ink)
        c.drawPath(flecks, ink)
        ink.color = rgb(leaf)
        c.drawPath(fallen, ink)
    }

    fun branch(k: Int, length: Float, arc: Float) {
        val x = length * .43f
        val y = arc * .5f
        with(sprays[k]) {
            moveTo(1f, 0f)
            quadTo(x, y - 29f, length, arc)
            quadTo(.81f * length, y - 20f, .69f * length, y - 19f)
            quadTo(x, y - 27f, .24f * length, .52f * y - 15f)
            quadTo(.12f * length, .26f * y - 11f, 1f, 0f)
            close()
        }
    }

    fun leaf(k: Int, x: Float, y: Float, dx: Float, dy: Float) {
        // A narrow ridge follows the upper curve, tapering before the tip.
        val px = x + dx * .49f
        val py = y + dy * .5f - 17f
        with(sprays[k]) {
            moveTo(x, y)
            quadTo(px, py + 1f, x + dx, y + dy)
            quadTo(px, py - 10f, x, y)
            close()
        }
    }

    val cap = Path().apply {
        moveTo(-49f,-112f)
        quadTo(-52f,-121f,-37f,-122f)
        quadTo(-29f,-123f,-21f,-134f)
        quadTo(-17f,-141f,-6f,-140f)
        quadTo(9f,-146f,21f,-133f)
        quadTo(29f,-122f,39f,-122f)
        quadTo(53f,-122f,49f,-110f)
        quadTo(47f,-106f,37f,-110f)
        quadTo(32f,-115f,22f,-112f)
        quadTo(13f,-108f,4f,-112f)
        quadTo(-7f,-116f,-16f,-112f)
        quadTo(-27f,-108f,-33f,-111f)
        quadTo(-47f,-106f,-49f,-112f)
        close()
    }
}
