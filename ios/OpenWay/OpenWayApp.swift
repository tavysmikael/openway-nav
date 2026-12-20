import SwiftUI

@main
struct OpenWayApp: App {
    var body: some Scene {
        WindowGroup { PlannerView() }
    }
}

struct PlannerView: View {
    @StateObject private var planner = Planner()
    @State private var failedMap = false
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        GeometryReader { geometry in
            let wide = geometry.size.width >= 690 && geometry.size.width > geometry.size.height
            if wide {
                HStack(spacing: 0) {
                    map
                    controls.frame(width: min(350, geometry.size.width * 0.46))
                }
            } else {
                VStack(spacing: 0) {
                    map.frame(height: max(180, geometry.size.height * 0.49))
                    controls
                }
            }
        }
        .tint(Color(red: 0.03, green: 0.40, blue: 0.47))
        .onChange(of: planner.online) { _, _ in failedMap = false }
    }

    private var map: some View {
        RouteMap(
            route: planner.route, origin: planner.origin, destination: planner.destination,
            sample: planner.sample, online: planner.online, dark: colorScheme == .dark,
            select: planner.select,
            mapFailed: { DispatchQueue.main.async { failedMap = true } }
        )
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .overlay(alignment: .topLeading) {
            if !planner.online || failedMap {
                Text("Mapa-base indisponível")
                    .font(.footnote)
                    .padding(8)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 7))
                    .padding(8)
            }
        }
        .overlay(alignment: .bottomTrailing) {
            Link("© OpenStreetMap · OpenFreeMap", destination: URL(string: "https://www.openstreetmap.org/copyright")!)
                .font(.caption2)
                .padding(5)
                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 5))
                .padding(8)
        }
    }

    private var controls: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("OpenWay Nav").font(.title2.bold())
                Text(planner.positionLabel).font(.callout)
                if planner.phase == .ready { planning } else { simulation }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
        }
        .background(.background)
    }

    @ViewBuilder private var planning: some View {
        Text(planner.origin == nil ? "Toque no mapa para marcar a origem." :
                planner.destination == nil ? "Toque no mapa para marcar o destino." : "Origem e destino selecionados.")
        if !planner.online { Text("Sem conexão").foregroundStyle(.secondary) }
        if planner.loading { ProgressView("Calculando rota…") }
        if !planner.message.isEmpty { Text(planner.message).font(.callout) }
        HStack {
            Button(planner.failed ? "Tentar novamente" : "Calcular rota", action: planner.calculate)
                .buttonStyle(.borderedProminent)
                .disabled(planner.destination == nil || planner.loading || !planner.online)
            Button("Limpar", action: planner.clear).buttonStyle(.bordered).disabled(planner.origin == nil)
        }
        if let route = planner.route {
            Text("\(route.kilometers.formatted(.number.precision(.fractionLength(1)).locale(Locale(identifier: "pt_BR")))) km · \(max(1, Int((route.seconds / 60).rounded()))) min estimados")
                .font(.headline)
            HStack {
                Button("Iniciar simulação", action: planner.start).buttonStyle(.borderedProminent)
                Button("Salvar rota", action: planner.save).buttonStyle(.bordered)
            }
            DisclosureGroup("Manobras (\(route.maneuvers.count))") {
                ForEach(Array(route.maneuvers.enumerated()), id: \.offset) { entry in
                    Text(entry.element.instruction)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.vertical, 3)
                }
            }
        }
        Divider()
        Text("Disponibilidade offline").font(.headline)
        Text(planner.hasSaved ? "Rota salva neste aparelho" : "Nenhuma rota salva")
        Text("Mapa-base offline: indisponível\nRecálculo offline: indisponível").font(.callout)
        if planner.hasSaved {
            HStack {
                Button("Abrir rota salva", action: planner.openSaved).buttonStyle(.bordered)
                Button("Remover", action: planner.removeSaved).buttonStyle(.bordered)
            }
        }
    }

    @ViewBuilder private var simulation: some View {
        Text(planner.phase == .paused ? "Simulação pausada" :
                planner.phase == .arrived ? "Chegada" : "Simulação em andamento")
        if let sample = planner.sample {
            Text(sample.instruction).font(.title2.bold())
            if planner.phase != .arrived {
                Text("\(Int(sample.metersToManeuver.rounded())) m até a manobra")
            }
            ProgressView(value: Double(sample.progress))
            Text("\(Int(sample.progress * 100))% do percurso")
        }
        HStack {
            if planner.phase == .running {
                Button("Pausar", action: planner.pause).buttonStyle(.borderedProminent)
            }
            if planner.phase == .paused {
                Button("Retomar", action: planner.resume).buttonStyle(.borderedProminent)
            }
            Button("Encerrar", action: planner.end).buttonStyle(.bordered)
        }
    }
}
