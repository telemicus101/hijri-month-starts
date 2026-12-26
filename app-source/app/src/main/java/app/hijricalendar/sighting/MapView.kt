package app.hijricalendar.sighting

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import app.hijricalendar.R
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.WorldOutlines
import app.hijricalendar.data.nameIn
import app.hijricalendar.moon.MapArea
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityMap
import kotlin.math.ceil

/** A flat map of the world, coloured by [VisibilityMap], that can be dragged, zoomed and tapped. */
class MapView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** Called with the point that was tapped, and how far off a finger can be, in degrees. */
    var onTap: (Place, Double) -> Unit = { _, _ -> }

    /** Called with a city whose name was tapped. */
    var onTapName: (ObservingPlace) -> Unit = {}

    /** Called when the map has come to rest somewhere else. */
    var onMoved: () -> Unit = {}

    var outlines: WorldOutlines? = null
        set(value) { field = value; invalidate() }

    /** The places to name, the most important first. Those that would cover another name are left out. */
    var cities: List<ObservingPlace> = emptyList()
        set(value) { field = value; invalidate() }

    var marker: ObservingPlace? = null
        set(value) { field = value; invalidate() }

    /** The person's own place, if another one is marked. */
    var home: ObservingPlace? = null
        set(value) { field = value; invalidate() }

    /** Where buttons lie over the map, so that no name or letter goes under them. */
    var covered: List<RectF> = emptyList()
        set(value) { field = value; invalidate() }

    /** Whether the world fills the height at first, on a map that is higher than the world is at this width. */
    var fillsHeightAtFirst = false

    private class Picture(val map: VisibilityMap, val bitmap: Bitmap)

    /** Where the names are on the screen now. */
    private var names: List<Pair<RectF, ObservingPlace>> = emptyList()

    private var world: Picture? = null
    private var closeUp: Picture? = null

    /** 1 shows the whole world. */
    var zoom = 1.0
        private set
    var middleLatitude = 0.0
        private set
    var middleLongitude = 0.0
        private set

    private val pixel = resources.displayMetrics.density
    private val picturePaint = Paint()
    private val coastPaint = linePaint(0xE6FFFFFF.toInt(), 1.1f)
    private val borderPaint = linePaint(0x80FFFFFF.toInt(), 0.7f)
    private val limitPaint = linePaint(0xB3FFFFFF.toInt(), 1f).apply { pathEffect = DashPathEffect(floatArrayOf(6 * pixel, 5 * pixel), 0f) }
    private val ringPaint = linePaint(Color.WHITE, 2.5f).apply { style = Paint.Style.STROKE }
    private val ringEdgePaint = linePaint(Color.BLACK, 5f).apply { style = Paint.Style.STROKE }
    private val homePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.sun) }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val letterPaint = textPaint(13f, 0xBEFFFFFF.toInt()).apply { textAlign = Paint.Align.CENTER }
    private val namePaint = textPaint(12f).apply { setShadowLayer(3 * pixel, 0f, 0f, Color.BLACK) }
    private val target = RectF()

    private fun linePaint(ink: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; strokeWidth = width * pixel }
    private fun textPaint(size: Float, ink: Int = Color.WHITE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        isFakeBoldText = true
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)
    }

    /** Pixels in a degree. */
    private val scale get() = minOf(width / 360.0, height / 180.0) * zoom

    /** What can be seen of the world now. */
    val visibleArea: MapArea
        get() = MapArea(
            longitudeAt(0f).coerceIn(-180.0, 180.0), latitudeAt(height.toFloat()).coerceIn(-90.0, 90.0),
            longitudeAt(width.toFloat()).coerceIn(-180.0, 180.0), latitudeAt(0f).coerceIn(-90.0, 90.0),
        )

    /** The size of square that is worth working out at this zoom, in degrees. */
    val worthwhileStep: Double
        get() {
            var step = VisibilityMap.WORLD_STEP
            while (step * scale > LARGEST_SQUARE * pixel) step /= 2
            return step
        }

    private fun x(longitude: Double) = ((longitude - middleLongitude) * scale + width / 2.0).toFloat()
    private fun y(latitude: Double) = ((middleLatitude - latitude) * scale + height / 2.0).toFloat()
    private fun longitudeAt(x: Float) = middleLongitude + (x - width / 2.0) / scale
    private fun latitudeAt(y: Float) = middleLatitude - (y - height / 2.0) / scale

    fun showWorld(map: VisibilityMap?) {
        world = map?.let(::paint)
        closeUp = null
        invalidate()
    }

    /** Lays a sharper [map] of a smaller area over the world. */
    fun showCloseUp(map: VisibilityMap) {
        closeUp = paint(map)
        invalidate()
    }

    private fun paint(map: VisibilityMap): Picture {
        val colors = IntArray(Outlook.ALL.size) { context.getColor(Outlook.ALL[it].color) }
        val pixels = IntArray(map.columns * map.rows) { colors[map[it % map.columns, it / map.columns].index] }
        return Picture(map, Bitmap.createBitmap(pixels, map.columns, map.rows, Bitmap.Config.ARGB_8888))
    }

    fun lookAt(latitude: Double, longitude: Double, newZoom: Double) {
        middleLatitude = latitude
        middleLongitude = longitude
        zoom = newZoom.coerceIn(1.0, LARGEST_ZOOM)
        fillsHeightAtFirst = false
        keepInWorld()
        invalidate()
    }

    /** Zooms around a point that stays where it is. */
    private fun zoomBy(factor: Double, x: Float, y: Float) {
        val longitude = longitudeAt(x)
        val latitude = latitudeAt(y)
        zoom = (zoom * factor).coerceIn(1.0, LARGEST_ZOOM)
        middleLongitude = longitude - (x - width / 2.0) / scale
        middleLatitude = latitude + (y - height / 2.0) / scale
        keepInWorld()
        invalidate()
    }

    /** For the buttons, which zoom towards the marker if it is in sight. */
    fun zoomBy(factor: Double) {
        val spot = marker?.place?.takeIf { x(it.longitude) in 0f..width.toFloat() && y(it.latitude) in 0f..height.toFloat() }
        zoomBy(factor, spot?.let { x(it.longitude) } ?: (width / 2f), spot?.let { y(it.latitude) } ?: (height / 2f))
        onMoved()
    }

    /** Whether the world is at least as high as a map of this size, at this zoom. */
    private fun covers(width: Int, height: Int) = minOf(width / 360.0, height / 180.0) * zoom * 180 >= height - 1

    private fun keepInWorld() {
        if (width == 0 || height == 0) return
        val spareLongitude = maxOf(180 - width / 2.0 / scale, 0.0)
        val spareLatitude = maxOf(90 - height / 2.0 / scale, 0.0)
        middleLongitude = middleLongitude.coerceIn(-spareLongitude, spareLongitude)
        middleLatitude = middleLatitude.coerceIn(-spareLatitude, spareLatitude)
    }

    /** The marked place stays in sight when a panel takes some of the room. */
    override fun onSizeChanged(newWidth: Int, newHeight: Int, oldWidth: Int, oldHeight: Int) {
        val spot = marker?.place
        if (fillsHeightAtFirst && newWidth > 0 && newHeight > 0) {
            fillsHeightAtFirst = false
            zoom = maxOf(newHeight / 180.0, newWidth / 360.0) / minOf(newHeight / 180.0, newWidth / 360.0)
            spot?.let { middleLongitude = it.longitude }
        } else if (oldHeight > 0 && covers(oldWidth, oldHeight) && !covers(newWidth, newHeight)) {
            // More room, for example the whole screen, is filled again.
            zoom *= newHeight / (180 * scale)
            post { onMoved() }
        } else if (spot != null && oldHeight > 0) {
            val oldY = (middleLatitude - spot.latitude) * scale + oldHeight / 2.0
            if (oldY in 0.0..oldHeight.toDouble() && y(spot.latitude) !in 0f..newHeight.toFloat()) middleLatitude = spot.latitude
        }
        keepInWorld()
    }

    /**
     * Twice as wide as high, like the world. In landscape that leaves room beside it to scroll the page.
     * Where the layout gives it a height, it fills that.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val high = minOf(MeasureSpec.getSize(widthMeasureSpec) / 2, (resources.displayMetrics.heightPixels * 0.6).toInt())
        setMeasuredDimension(high * 2, high)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(context.getColor(R.color.night_sky))
        val shown = visibleArea
        for (picture in listOfNotNull(world, closeUp)) {
            val area = picture.map.area
            target.set(x(area.west), y(area.north), x(area.east), y(area.south))
            canvas.drawBitmap(picture.bitmap, null, target, picturePaint)
        }
        // Nothing is written over the marker, and no letter over a name or a dashed line.
        val taken = ArrayList(covered)
        if (world != null) for (limit in listOf(Assessment.RELIABLE_LATITUDE, -Assessment.RELIABLE_LATITUDE)) {
            val y = y(limit.toDouble())
            canvas.drawLine(x(-180.0), y, x(180.0), y, limitPaint)
            taken += RectF(0f, y - 1, width.toFloat(), y + 1)
        }
        drawOutlines(canvas, shown)
        val spot = marker?.place
        if (spot != null) taken += box(x(spot.longitude), y(spot.latitude), MARKER_RADIUS * pixel)
        drawNames(canvas, taken)
        drawLetters(canvas, taken)
        home?.place?.takeIf { it != spot }?.let {
            canvas.drawCircle(x(it.longitude), y(it.latitude), 6.5f * pixel, dotPaint)
            canvas.drawCircle(x(it.longitude), y(it.latitude), 5 * pixel, homePaint)
        }
        if (spot != null) for (paint in listOf(ringEdgePaint, ringPaint)) {
            canvas.drawCircle(x(spot.longitude), y(spot.latitude), 7 * pixel, paint)
        }
    }

    private fun drawOutlines(canvas: Canvas, shown: MapArea) {
        val detail = outlines?.let { if (zoom < FINE_FROM_ZOOM) it.rough else it.fine } ?: return
        val scale = scale
        canvas.save()
        canvas.translate((width / 2.0 - middleLongitude * scale).toFloat(), (height / 2.0 + middleLatitude * scale).toFloat())
        canvas.scale(scale.toFloat(), -scale.toFloat())
        for ((lines, paint) in listOf(detail.borders to borderPaint, detail.coasts to coastPaint)) {
            val width = paint.strokeWidth
            paint.strokeWidth = (width / scale).toFloat()
            for (line in lines) {
                val area = line.area
                if (area.east < shown.west || area.west > shown.east || area.north < shown.south || area.south > shown.north) continue
                canvas.drawLines(line.ends, paint)
            }
            paint.strokeWidth = width
        }
        canvas.restore()
    }

    /** The zones' own letters, spread over them, for those who can't tell the colours apart. */
    private fun drawLetters(canvas: Canvas, taken: List<RectF>) {
        val world = world ?: return
        val gap = LETTER_GAP * pixel
        // The letters keep to the same spots of the world while it is dragged.
        val startX = (x(0.0) % gap + gap) % gap
        val startY = (y(0.0) % gap + gap) % gap
        for (row in 0..ceil(height / gap).toInt()) for (column in 0..ceil(width / gap).toInt()) {
            val left = startX + (column - 0.5f) * gap
            val top = startY + (row - 0.5f) * gap
            val longitude = longitudeAt(left)
            val latitude = latitudeAt(top)
            if (longitude !in -180.0..180.0 || latitude !in -90.0..90.0) continue
            val zone = world.map.at(latitude, longitude).zone ?: continue
            val box = box(left, top, letterPaint.textSize / 2 + 3 * pixel)
            if (taken.any { RectF.intersects(it, box) }) continue
            canvas.drawText(zone.letter.toString(), left, top + letterPaint.textSize / 3, letterPaint)
        }
    }

    private fun box(x: Float, y: Float, reach: Float) = RectF(x - reach, y - reach, x + reach, y + reach)

    /** Adds the space that each name fills to [taken]. */
    private fun drawNames(canvas: Canvas, taken: MutableList<RectF>) {
        val marker = marker
        val drawn = ArrayList<Pair<RectF, ObservingPlace>>()
        // The marked place comes first. Its ring stands for the dot, and it needs no second name.
        for (city in listOfNotNull(marker) + cities.filter { zoom >= NAMES_FROM_ZOOM && it.name != marker?.name }) {
            val name = city.nameIn(context)
            val x = x(city.place.longitude)
            val y = y(city.place.latitude)
            val away = (if (city == marker) MARKER_RADIUS + 2 else 6) * pixel
            // The box also covers the dot, but not the ring, which already has its own.
            val toDot = if (city == marker) 0f else away + 4 * pixel
            val wide = namePaint.measureText(name) + 4 * pixel
            val top = y - namePaint.textSize
            val bottom = y + namePaint.textSize / 2
            // After the dot, or before it where there is no room.
            val box = listOf(RectF(x + away - toDot, top, x + away + wide, bottom), RectF(x - away - wide, top, x - away + toDot, bottom))
                .find { box -> box.left >= 0 && box.right <= width && box.top >= 0 && box.bottom <= height && taken.none { RectF.intersects(it, box) } }
                ?: continue
            val start = if (box.right > x + away) x + away else x - away - wide + 4 * pixel
            taken += box
            drawn += box to city
            if (city != marker) canvas.drawCircle(x, y, 2.5f * pixel, dotPaint)
            canvas.drawText(name, start, y + namePaint.textSize / 3, namePaint)
        }
        names = drawn
    }

    private val scales = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoomBy(detector.scaleFactor.toDouble(), detector.focusX, detector.focusY)
            return true
        }
    })

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(event: MotionEvent) = true

        override fun onScroll(first: MotionEvent?, event: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            middleLongitude += distanceX / scale
            middleLatitude -= distanceY / scale
            keepInWorld()
            invalidate()
            return true
        }

        override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
            val latitude = latitudeAt(event.y)
            val longitude = longitudeAt(event.x)
            val name = names.find { (box, _) -> box.contains(event.x, event.y) }
            when {
                name != null -> onTapName(name.second)
                latitude in -90.0..90.0 && longitude in -180.0..180.0 ->
                    onTap(Place(latitude, longitude), minOf(FINGER * pixel / scale, FARTHEST_CITY))
            }
            return performClick()
        }

        override fun onDoubleTap(event: MotionEvent): Boolean {
            zoomBy(2.5, event.x, event.y)
            return true
        }
    }).apply { setIsLongpressEnabled(false) }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // The page scrolls under one finger until the map is zoomed in.
        parent.requestDisallowInterceptTouchEvent(event.pointerCount > 1 || zoom > 1)
        scales.onTouchEvent(event)
        if (!scales.isInProgress) gestures.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) onMoved()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    companion object {
        const val NAMES_FROM_ZOOM = 1.4
        private const val FINE_FROM_ZOOM = 3.0
        const val LARGEST_ZOOM = 60.0

        /** In dp. */
        private const val LARGEST_SQUARE = 1.7
        private const val LETTER_GAP = 44
        private const val MARKER_RADIUS = 9
        private const val FINGER = 14

        /** A tap on the whole world can miss a city by this many degrees, about 150 kilometres. */
        private const val FARTHEST_CITY = 1.4
    }
}
