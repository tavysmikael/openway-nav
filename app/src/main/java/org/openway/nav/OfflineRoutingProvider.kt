package org.openway.nav

internal interface OfflineRoutingProvider {
    fun calculateOfflineRoute(origin: Point, destination: Point): Route
}

internal class OutsideOfflineRegion : Exception()
internal class RouteUnavailable(cause: Throwable? = null) : Exception(cause)
