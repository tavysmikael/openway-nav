import OpenWayCore
import XCTest

final class CoreTests: XCTestCase {
    func testSharedCoreControlsSimulationAndPositionSource() throws {
        let shape = try XCTUnwrap(RouteKt.decodePolyline6OrNull(encoded: "??o}@o}@"))
        let route = Route(shape: shape, kilometers: 0.1, seconds: 10, maneuvers: [
            Maneuver(instruction: "Siga em frente", start: 0, end: 1, seconds: 10),
            Maneuver(instruction: "Chegada", start: 1, end: 1, seconds: 0),
        ])
        let simulation = Simulation(route: route)
        XCTAssertEqual(PositionSourceKt.positionSource(phase: simulation.phase).label, "Posição Galileo indisponível")
        simulation.start()
        simulation.advance(seconds: 3)
        simulation.pause()
        simulation.advance(seconds: 8)
        XCTAssertEqual(simulation.sample().progress, 0.3, accuracy: 0.001)
        XCTAssertEqual(PositionSourceKt.positionSource(phase: simulation.phase).label, "Posição simulada · 10×")
        simulation.resume()
        simulation.advance(seconds: 7)
        XCTAssertEqual(simulation.phase, .arrived)
        XCTAssertEqual(simulation.sample().progress, 1)
        XCTAssertNil(RouteKt.decodePolyline6OrNull(encoded: "??_"))
    }
}
