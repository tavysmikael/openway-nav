import Foundation
import Network
import OpenWayCore
import SwiftUI

struct Coordinate: Codable, Equatable {
    let lat: Double
    let lon: Double
}

private struct SavedPlan: Codable {
    let version: Int
    let origin: Coordinate
    let destination: Coordinate
    let response: Data
}

private struct ValhallaResponse: Decodable {
    struct Trip: Decodable {
        struct Summary: Decodable { let length: Double; let time: Double }
        struct Leg: Decodable {
            struct Step: Decodable {
                let instruction: String
                let begin_shape_index: Int32
                let end_shape_index: Int32
                let time: Double
            }
            let shape: String
            let maneuvers: [Step]
        }
        let summary: Summary
        let legs: [Leg]
    }
    let trip: Trip

    func makeRoute() throws -> Route {
        let summary = trip.summary
        guard let leg = trip.legs.first, let shape = RouteKt.decodePolyline6OrNull(encoded: leg.shape),
              shape.count >= 2, summary.length.isFinite, summary.length >= 0,
              summary.time.isFinite, summary.time > 0, !leg.maneuvers.isEmpty,
              leg.maneuvers.allSatisfy({ step in
                  step.begin_shape_index >= 0 && step.end_shape_index >= step.begin_shape_index &&
                  Int(step.end_shape_index) < shape.count && step.time.isFinite && step.time >= 0
              }) else { throw RoutingError.unavailable }
        let maneuvers = leg.maneuvers.map {
            Maneuver(instruction: $0.instruction, start: $0.begin_shape_index, end: $0.end_shape_index, seconds: $0.time)
        }
        return Route(shape: shape, kilometers: summary.length, seconds: summary.time, maneuvers: maneuvers)
    }
}

private enum RoutingError: Error { case unavailable, connection }

private struct RouteRequest: Encodable {
    let locations: [Coordinate]
    let costing = "auto"
    let units = "kilometers"
    let language = "pt-BR"
    let shape_format = "polyline6"
}

@MainActor
final class Planner: ObservableObject {
    @Published private(set) var origin: Coordinate?
    @Published private(set) var destination: Coordinate?
    @Published private(set) var route: Route?
    @Published private(set) var phase: Phase = .ready
    @Published private(set) var sample: Sample?
    @Published private(set) var online = true
    @Published private(set) var loading = false
    @Published private(set) var failed = false
    @Published private(set) var message = ""
    @Published private(set) var hasSaved = false

    var positionLabel: String { PositionSourceKt.positionSource(phase: phase).label }

    private var simulation: Simulation?
    private let defaults = UserDefaults.standard
    private let savedKey = "openway.saved-plan.v1"
    private let endpoint: URL
    private let network = NWPathMonitor()
    private var response: Data?
    private var task: Task<Void, Never>?
    private var ticker: Task<Void, Never>?

    init() {
        let defaultURL = URL(string: "https://valhalla1.openstreetmap.de/route")!
        let configured = ProcessInfo.processInfo.environment["OPENWAY_VALHALLA_ROUTE"].flatMap(URL.init(string:))
        endpoint = configured ?? defaultURL
        hasSaved = defaults.data(forKey: savedKey) != nil
        network.pathUpdateHandler = { [weak self] path in
            let available = path.status == .satisfied
            Task { @MainActor [weak self] in self?.online = available }
        }
        network.start(queue: DispatchQueue(label: "org.openway.nav.network"))
    }

    deinit {
        network.cancel()
        task?.cancel()
        ticker?.cancel()
    }

    private func resetRoute() {
        task?.cancel()
        ticker?.cancel()
        route = nil
        response = nil
        sample = nil
        phase = .ready
        loading = false
        failed = false
        message = ""
        simulation = nil
    }

    func select(_ coordinate: Coordinate) {
        guard phase == .ready else { return }
        resetRoute()
        if origin == nil || destination != nil {
            origin = coordinate
            destination = nil
        } else {
            destination = coordinate
        }
    }

    func clear() {
        resetRoute()
        origin = nil
        destination = nil
    }

    func calculate() {
        guard let origin, let destination, online else { return }
        resetRoute()
        loading = true
        let endpoint = endpoint
        task = Task { [weak self] in
            do {
                var request = URLRequest(url: endpoint, timeoutInterval: 20)
                request.httpMethod = "POST"
                request.setValue("application/json", forHTTPHeaderField: "Content-Type")
                request.httpBody = try JSONEncoder().encode(RouteRequest(locations: [origin, destination]))
                let (data, result) = try await URLSession.shared.data(for: request)
                guard !Task.isCancelled else { return }
                guard let http = result as? HTTPURLResponse else { throw RoutingError.connection }
                if [400, 404, 422].contains(http.statusCode) { throw RoutingError.unavailable }
                guard http.statusCode == 200 else { throw RoutingError.connection }
                try self?.load(data)
            } catch {
                guard !Task.isCancelled else { return }
                self?.failed = true
                self?.message = error is DecodingError || (error as? RoutingError) == .unavailable
                    ? "Rota indisponível. Confira os pontos."
                    : "Erro de conexão com o Valhalla."
            }
            self?.loading = false
        }
    }

    private func load(_ data: Data) throws {
        let result = try JSONDecoder().decode(ValhallaResponse.self, from: data).makeRoute()
        response = data
        route = result
        simulation = Simulation(route: result)
    }

    func save() {
        guard let origin, let destination, let response else { return }
        do {
            let data = try JSONEncoder().encode(SavedPlan(version: 1, origin: origin, destination: destination, response: response))
            defaults.set(data, forKey: savedKey)
            hasSaved = true
            message = "Rota salva neste aparelho."
        } catch {
            message = "Não foi possível salvar a rota."
        }
    }

    func openSaved() {
        guard let data = defaults.data(forKey: savedKey) else { return }
        do {
            let plan = try JSONDecoder().decode(SavedPlan.self, from: data)
            guard plan.version == 1 else { throw RoutingError.unavailable }
            resetRoute()
            try load(plan.response)
            origin = plan.origin
            destination = plan.destination
            message = "Rota salva aberta, sem recálculo."
        } catch {
            message = "Não foi possível abrir a rota salva."
        }
    }

    func removeSaved() {
        defaults.removeObject(forKey: savedKey)
        hasSaved = false
        message = "Rota removida."
    }

    func start() {
        simulation?.start()
        refresh()
        tick()
    }

    func pause() {
        ticker?.cancel()
        simulation?.pause()
        refresh()
    }

    func resume() {
        simulation?.resume()
        refresh()
        tick()
    }

    func end() {
        ticker?.cancel()
        simulation?.end()
        refresh()
    }

    private func refresh() {
        phase = simulation?.phase ?? .ready
        sample = phase == .ready ? nil : simulation?.sample()
    }

    private func tick() {
        ticker?.cancel()
        ticker = Task { [weak self] in
            var last = ProcessInfo.processInfo.systemUptime
            while !Task.isCancelled {
                do { try await Task.sleep(for: .milliseconds(100)) } catch { return }
                guard let self, self.phase == .running else { return }
                let now = ProcessInfo.processInfo.systemUptime
                self.simulation?.advance(seconds: (now - last) * 10)
                last = now
                self.refresh()
            }
        }
    }
}
