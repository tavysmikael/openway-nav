package org.openway.nav

enum class PositionSource(val label: String) {
    GALILEO_UNAVAILABLE("Posição Galileo indisponível"),
    SIMULATED("Posição simulada · 10×"),
}

fun positionSource(phase: Phase): PositionSource =
    if (phase == Phase.READY) PositionSource.GALILEO_UNAVAILABLE else PositionSource.SIMULATED
