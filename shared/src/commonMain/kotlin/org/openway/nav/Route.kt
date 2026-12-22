package org.openway.nav

import kotlin.math.*

data class Point(val lat: Double, val lon: Double) {
    init {
        require(lat in -90.0..90.0 && lon in -180.0..180.0)
    }
}

data class Maneuver(val instruction: String, val start: Int, val end: Int, val seconds: Double)
data class Route(val shape: List<Point>, val kilometers: Double, val seconds: Double, val maneuvers: List<Maneuver>) {
    init {
        require(shape.size >= 2 && kilometers.isFinite() && kilometers >= 0)
        require(seconds.isFinite() && seconds > 0 && maneuvers.isNotEmpty())
        require(maneuvers.all {
            it.start in shape.indices && it.end in it.start..shape.lastIndex && it.seconds.isFinite() && it.seconds >= 0
        })
    }
}

enum class Phase { READY, RUNNING, PAUSED, ARRIVED }

data class Sample(val point: Point, val progress: Float, val instruction: String, val metersToManeuver: Double)

class Simulation(private val route: Route) {
    private val distances = route.shape.zipWithNext(::distance).runningFold(0.0, Double::plus)
    private val travel = route.maneuvers.filter { it.seconds > 0 && it.end > it.start }
        .ifEmpty { listOf(Maneuver(route.maneuvers.first().instruction, 0, route.shape.lastIndex, route.seconds)) }
    private val times = travel.map { it.seconds }.runningFold(0.0, Double::plus)
    var phase = Phase.READY
        private set
    private var elapsed = 0.0

    fun start() { elapsed = 0.0; phase = Phase.RUNNING }
    fun pause() { if (phase == Phase.RUNNING) phase = Phase.PAUSED }
    fun resume() { if (phase == Phase.PAUSED) phase = Phase.RUNNING }
    fun end() { elapsed = 0.0; phase = Phase.READY }

    fun advance(seconds: Double) {
        require(seconds.isFinite() && seconds >= 0)
        if (phase != Phase.RUNNING) return
        elapsed = (elapsed + seconds).coerceAtMost(route.seconds)
        if (elapsed >= route.seconds) phase = Phase.ARRIVED
    }

    fun sample(): Sample {
        val progress = (elapsed / route.seconds).toFloat()
        if (phase == Phase.ARRIVED) return Sample(route.shape.last(), 1f, "Você chegou", 0.0)
        val time = elapsed / route.seconds * times.last()
        val leg = (times.indexOfFirst { it > time } - 1).takeIf { it >= 0 } ?: travel.lastIndex
        val step = travel[leg]
        val fraction = ((time - times[leg]) / step.seconds).coerceIn(0.0, 1.0)
        val start = distances[step.start]
        val end = distances[step.end]
        val traveled = start + fraction * (end - start)
        val search = distances.binarySearch(traveled, step.start, step.end + 1)
        val point = if (search >= 0) route.shape[search] else {
            val next = -search - 1
            val previous = next - 1
            val ratio = (traveled - distances[previous]) / (distances[next] - distances[previous])
            val a = route.shape[previous]
            val b = route.shape[next]
            Point(a.lat + ratio * (b.lat - a.lat), a.lon + ratio * (b.lon - a.lon))
        }
        val nextInstruction = route.maneuvers.firstOrNull { it.start >= step.end && it !== step }
        return Sample(point, progress, nextInstruction?.instruction ?: "Chegada ao destino", end - traveled)
    }
}

private fun distance(a: Point, b: Point): Double {
    val latA = a.lat * PI / 180
    val latB = b.lat * PI / 180
    val deltaLon = (b.lon - a.lon) * PI / 180
    val value = sin((latB - latA) / 2).pow(2) + cos(latA) * cos(latB) * sin(deltaLon / 2).pow(2)
    return 12_742_000 * asin(sqrt(value.coerceIn(0.0, 1.0)))
}

fun decodePolyline6(encoded: String): List<Point> {
    var offset = 0
    fun delta(): Long {
        var value = 0L
        for (shift in 0..30 step 5) {
            require(offset < encoded.length)
            val group = encoded[offset++].code - 63
            require(group in 0..63)
            value = value or ((group and 31).toLong() shl shift)
            if (group < 32) return (value shr 1) xor -(value and 1)
        }
        error("Polyline inválida")
    }

    var latitude = 0L
    var longitude = 0L
    return buildList {
        while (offset < encoded.length) {
            latitude += delta()
            longitude += delta()
            add(Point(latitude / 1e6, longitude / 1e6))
        }
    }
}

fun decodePolyline6OrNull(encoded: String): List<Point>? =
    runCatching { decodePolyline6(encoded) }.getOrNull()
