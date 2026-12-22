package org.openway.nav.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import org.openway.nav.Point
import org.openway.nav.Phase
import org.openway.nav.Route
import org.openway.nav.Sample
import org.openway.nav.positionSource
import kotlin.math.cos

internal class DemoSurface(private val route: Route) : SurfaceCallback {
    private var surface: Surface? = null
    private var visible: Rect? = null
    private var stable: Rect? = null
    private var sample: Sample? = null
    private var phase = Phase.READY
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Path()
    private var guidanceKey: Pair<String, Int>? = null
    private var guidance: StaticLayout? = null
    private val west = route.shape.minOf(Point::lon)
    private val east = route.shape.maxOf(Point::lon)
    private val north = route.shape.maxOf(Point::lat)
    private val south = route.shape.minOf(Point::lat)
    private val longitudeScale = cos(Math.toRadians((north + south) / 2.0))

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surface = container.surface
        draw()
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        if (surface == container.surface) {
            surface = null
            visible = null
            stable = null
        }
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = Rect(visibleArea)
        draw()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        stable = Rect(stableArea)
        draw()
    }

    fun update(value: Sample?, valuePhase: Phase) {
        sample = value
        phase = valuePhase
        draw()
    }

    private fun draw() {
        val target = surface?.takeIf(Surface::isValid) ?: return
        val canvas = try { target.lockCanvas(null) } catch (_: IllegalArgumentException) { return }
        try {
            render(canvas)
        } finally {
            target.unlockCanvasAndPost(canvas)
        }
    }

    private fun render(canvas: Canvas) {
        canvas.drawColor(Color.rgb(9, 38, 45))
        val available = stable?.takeUnless(Rect::isEmpty) ?: visible?.takeUnless(Rect::isEmpty)
            ?: Rect(0, 0, canvas.width, canvas.height)
        val scale = (available.width() / 600f).coerceIn(0.55f, 2f)
        val margin = 38f * scale
        val usableWidth = (available.width() - 2 * margin).coerceAtLeast(1f)
        val usableHeight = (available.height() - 2 * margin - 92 * scale).coerceAtLeast(1f)
        val width = ((east - west) * longitudeScale).coerceAtLeast(1e-6)
        val height = (north - south).coerceAtLeast(1e-6)
        val fit = minOf(usableWidth / width, usableHeight / height)
        val left = available.exactCenterX() - width * fit / 2
        val top = available.exactCenterY() + 42 * scale - height * fit / 2
        fun x(point: Point) = (left + (point.lon - west) * longitudeScale * fit).toFloat()
        fun y(point: Point) = (top + (north - point.lat) * fit).toFloat()

        line.reset()
        route.shape.forEachIndexed { index, point ->
            if (index == 0) line.moveTo(x(point), y(point)) else line.lineTo(x(point), y(point))
        }
        paint.color = Color.rgb(98, 214, 194)
        paint.strokeWidth = 5 * scale
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.style = Paint.Style.STROKE
        canvas.drawPath(line, paint)
        paint.style = Paint.Style.FILL
        val first = route.shape.first()
        val last = route.shape.last()
        paint.color = Color.rgb(165, 220, 221)
        canvas.drawCircle(x(first), y(first), 5 * scale, paint)
        paint.color = Color.rgb(255, 157, 117)
        canvas.drawCircle(x(last), y(last), 5 * scale, paint)
        sample?.point?.let { point ->
            paint.color = Color.WHITE
            canvas.drawCircle(x(point), y(point), 9 * scale, paint)
            paint.color = Color.rgb(1, 115, 130)
            canvas.drawCircle(x(point), y(point), 6 * scale, paint)
        }

        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 23 * scale
        val status = if (phase == Phase.READY) "Prévia de trajeto" else positionSource(phase).label
        canvas.drawText(status, available.exactCenterX(), available.top + 29 * scale, paint)
        sample?.let { drawGuidance(canvas, available, scale, it) }
        paint.textSize = 15 * scale
        paint.color = Color.rgb(204, 230, 226)
        canvas.drawText("Traçado sem mapa-base · © OpenStreetMap · Valhalla",
            available.exactCenterX(), available.bottom - 9 * scale, paint)
    }

    private fun drawGuidance(canvas: Canvas, area: Rect, scale: Float, sample: Sample) {
        val text = when (phase) {
            Phase.ARRIVED -> "Chegada simulada"
            Phase.PAUSED -> "Simulação pausada · ${sample.metersToManeuver.toInt()} m até a manobra"
            else -> "${sample.metersToManeuver.toInt()} m · ${sample.instruction}"
        }
        val width = (area.width() - 36 * scale).toInt().coerceAtLeast(1)
        val key = text to width
        if (key != guidanceKey) {
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(204, 230, 226)
                textSize = 18 * scale
            }
            guidance = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            guidanceKey = key
        }
        canvas.save()
        canvas.translate(area.exactCenterX() - width / 2f, area.top + 40 * scale)
        guidance?.draw(canvas)
        canvas.restore()
    }
}
