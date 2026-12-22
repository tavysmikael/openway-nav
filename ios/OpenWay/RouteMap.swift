import CoreLocation
import MapLibre
import OpenWayCore
import SwiftUI

struct RouteMap: UIViewRepresentable {
    let route: Route?
    let origin: Coordinate?
    let destination: Coordinate?
    let sample: Sample?
    let online: Bool
    let dark: Bool
    let select: (Coordinate) -> Void
    let mapFailed: () -> Void

    private var style: URL? {
        if !online { return Bundle.main.url(forResource: "blank-style", withExtension: "json") }
        return URL(string: "https://tiles.openfreemap.org/styles/" + (dark ? "dark" : "liberty"))
    }

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> MLNMapView {
        let map = MLNMapView(frame: .zero, styleURL: style)
        map.delegate = context.coordinator
        map.accessibilityIdentifier = "route-map"
        map.setCenter(CLLocationCoordinate2D(latitude: -23.5505, longitude: -46.6333), zoomLevel: 13, animated: false)
        let gesture = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tap(_:)))
        gesture.delegate = context.coordinator
        gesture.cancelsTouchesInView = false
        map.addGestureRecognizer(gesture)
        return map
    }

    func updateUIView(_ map: MLNMapView, context: Context) {
        let coordinator = context.coordinator
        coordinator.parent = self
        if map.styleURL != style { map.styleURL = style }
        coordinator.drawPlan(on: map)
        if let sample {
            let point = CLLocationCoordinate2D(latitude: sample.point.lat, longitude: sample.point.lon)
            if let marker = coordinator.marker {
                marker.coordinate = point
            } else {
                let marker = MLNPointAnnotation()
                marker.title = "Posição simulada"
                marker.coordinate = point
                map.addAnnotation(marker)
                coordinator.marker = marker
            }
        } else if let marker = coordinator.marker {
            map.removeAnnotation(marker)
            coordinator.marker = nil
        }
    }

    final class Coordinator: NSObject, MLNMapViewDelegate, UIGestureRecognizerDelegate {
        var parent: RouteMap
        var marker: MLNPointAnnotation?
        private var drawnOrigin: Coordinate?
        private var drawnDestination: Coordinate?
        private var drawnRoute: Route?
        private var annotations: [MLNAnnotation] = []

        init(_ parent: RouteMap) { self.parent = parent }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                               shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool { true }

        @objc func tap(_ gesture: UITapGestureRecognizer) {
            guard let map = gesture.view as? MLNMapView else { return }
            let coordinate = map.convert(gesture.location(in: map), toCoordinateFrom: map)
            let longitude = ((coordinate.longitude + 180).truncatingRemainder(dividingBy: 360) + 360)
                .truncatingRemainder(dividingBy: 360) - 180
            parent.select(Coordinate(lat: coordinate.latitude, lon: longitude))
        }

        func drawPlan(on map: MLNMapView) {
            guard drawnOrigin != parent.origin || drawnDestination != parent.destination || drawnRoute !== parent.route else { return }
            map.removeAnnotations(annotations)
            annotations = []
            for (point, label) in [(parent.origin, "Origem"), (parent.destination, "Destino")] {
                guard let point else { continue }
                let annotation = MLNPointAnnotation()
                annotation.coordinate = CLLocationCoordinate2D(latitude: point.lat, longitude: point.lon)
                annotation.title = label
                annotations.append(annotation)
            }
            if let route = parent.route {
                let points = route.shape.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
                annotations.append(MLNPolyline(coordinates: points, count: UInt(points.count)))
            }
            map.addAnnotations(annotations)
            if parent.route != nil, !annotations.isEmpty {
                map.showAnnotations(annotations, edgePadding: UIEdgeInsets(top: 32, left: 32, bottom: 32, right: 32), animated: false)
            }
            drawnOrigin = parent.origin
            drawnDestination = parent.destination
            drawnRoute = parent.route
        }

        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor {
            UIColor(red: 0, green: 0.43, blue: 0.52, alpha: 1)
        }

        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat { 5 }

        func mapViewDidFailLoadingMap(_ mapView: MLNMapView, withError error: Error) { parent.mapFailed() }
    }
}
