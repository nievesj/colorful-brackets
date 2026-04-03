package com.github.nievesj.colorfulbrackets.colors
import java.awt.Color
import kotlin.math.abs
import kotlin.math.roundToInt
object ColorGenerator {
    enum class Hue(val label: String) {
        RAINBOW("Rainbow"), RED("Red"), ORANGE("Orange"), YELLOW("Yellow"),
        GREEN("Green"), BLUE("Blue"), PURPLE("Purple"), PINK("Pink"), MONOCHROME("Monochrome"),
    }
    enum class Luminosity(val label: String) { BRIGHT("Bright"), LIGHT("Light"), DARK("Dark") }
    fun generate(count: Int, hue: Hue, luminosity: Luminosity): List<Color> {
        val n = count.coerceIn(1, 30)
        return (0 until n).map { i -> hslToRgb(calcH(hue, i), calcS(hue, luminosity, i), calcL(luminosity, i)) }
    }
    private const val GA = 137.508f
    private fun calcH(h: Hue, i: Int): Float = when (h) {
        Hue.RAINBOW -> ((i * GA) % 360f) / 360f
        Hue.RED -> spread(0f, 20f, i) / 360f; Hue.ORANGE -> spread(20f, 50f, i) / 360f
        Hue.YELLOW -> spread(45f, 70f, i) / 360f; Hue.GREEN -> spread(80f, 160f, i) / 360f
        Hue.BLUE -> spread(190f, 260f, i) / 360f; Hue.PURPLE -> spread(260f, 310f, i) / 360f
        Hue.PINK -> spread(310f, 360f, i) / 360f; Hue.MONOCHROME -> 0f
    }
    private fun calcS(h: Hue, l: Luminosity, i: Int): Float {
        if (h == Hue.MONOCHROME) return 0f
        return when (l) { Luminosity.BRIGHT -> 0.70f + j(i,0)*0.25f; Luminosity.LIGHT -> 0.40f + j(i,0)*0.20f; Luminosity.DARK -> 0.65f + j(i,0)*0.25f }
    }
    private fun calcL(l: Luminosity, i: Int): Float = when (l) { Luminosity.BRIGHT -> 0.55f + j(i,1)*0.15f; Luminosity.LIGHT -> 0.72f + j(i,1)*0.12f; Luminosity.DARK -> 0.35f + j(i,1)*0.12f }
    private fun j(i: Int, s: Int): Float { val x = ((i*2654435761L+s*374761393L) and 0xFFFFFFFFL).toInt(); return abs(x.toFloat()/Int.MAX_VALUE.toFloat()) }
    private fun spread(min: Float, max: Float, i: Int): Float = min + ((i * GA) % (max - min))
    private fun hslToRgb(h: Float, s: Float, l: Float): Color {
        if (s == 0f) { val g = (l*255).roundToInt().coerceIn(0,255); return Color(g,g,g) }
        val q = if (l < 0.5f) l*(1f+s) else l+s-l*s; val p = 2f*l-q
        fun c(t0: Float): Int { var t=t0; if(t<0f)t+=1f; if(t>1f)t-=1f; val v=when{t<1f/6f->p+(q-p)*6f*t;t<0.5f->q;t<2f/3f->p+(q-p)*(2f/3f-t)*6f;else->p}; return (v*255).roundToInt().coerceIn(0,255) }
        return Color(c(h+1f/3f), c(h), c(h-1f/3f))
    }
}