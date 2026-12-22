package org.openway.nav

internal data class Satellite(val constellation: Int, val svid: Int, val usedInFix: Boolean)
internal data class ConstellationCount(val constellation: Int, val detected: Int, val usedInFix: Int)

internal fun summarizeSatellites(satellites: List<Satellite>): List<ConstellationCount> =
    satellites.groupBy { it.constellation }.toSortedMap().map { (constellation, group) ->
        val signals = group.groupBy { it.svid }
        ConstellationCount(constellation, signals.size, signals.values.count { it.any(Satellite::usedInFix) })
    }
