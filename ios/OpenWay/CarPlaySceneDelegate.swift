import CarPlay
import CoreLocation
import MapLibre
import OpenWayCore
import UIKit

/// Compiled with the iPhone app. Register this scene only in a provisioned
/// CarPlay navigation target; the normal app has no CarPlay entitlement.
@MainActor
final class CarPlaySceneDelegate: UIResponder, CPTemplateApplicationSceneDelegate {
    private var controller: CarPlayPreviewController?
    private var planner: Planner?

    func templateApplicationScene(
        _ scene: CPTemplateApplicationScene,
        didConnect interfaceController: CPInterfaceController,
        to window: CPWindow
    ) {
        let preview = CarPlayPreviewController()
        controller = preview
        planner = Planner()
        window.rootViewController = preview

        let template = CPMapTemplate()
        template.leadingNavigationBarButtons = [
            CPBarButton(title: "Rota salva") { [weak self] _ in
                self?.showSavedRoute()
            },
        ]
        interfaceController.setRootTemplate(template, animated: false, completion: nil)
    }

    func templateApplicationScene(
        _ scene: CPTemplateApplicationScene,
        didDisconnect interfaceController: CPInterfaceController,
        from window: CPWindow
    ) {
        window.rootViewController = nil
        controller = nil
        planner = nil
    }

    private func showSavedRoute() {
        guard let planner else { return }
        planner.openSaved()
        controller?.show(planner.route)
    }
}

@MainActor
private final class CarPlayPreviewController: UIViewController, MLNMapViewDelegate {
    private let map = MLNMapView(frame: .zero, styleURL: URL(string: "https://tiles.openfreemap.org/styles/liberty"))
    private let status = UILabel()
    private var line: MLNPolyline?

    override func loadView() {
        view = UIView()
        map.translatesAutoresizingMaskIntoConstraints = false
        map.delegate = self
        map.isUserInteractionEnabled = false
        map.setCenter(CLLocationCoordinate2D(latitude: -23.5505, longitude: -46.6333), zoomLevel: 12, animated: false)
        view.addSubview(map)

        status.translatesAutoresizingMaskIntoConstraints = false
        status.text = PositionSourceKt.positionSource(phase: .ready).label
        status.textColor = .label
        status.font = UIFont.preferredFont(forTextStyle: .headline)
        status.backgroundColor = .systemBackground
        status.textAlignment = .center
        status.numberOfLines = 2
        view.addSubview(status)

        NSLayoutConstraint.activate([
            map.topAnchor.constraint(equalTo: view.topAnchor),
            map.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            map.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            map.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            status.leadingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.leadingAnchor, constant: 16),
            status.trailingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.trailingAnchor, constant: -16),
            status.bottomAnchor.constraint(equalTo: view.safeAreaLayoutGuide.bottomAnchor, constant: -10),
        ])
    }

    func show(_ route: Route?) {
        if let line { map.removeAnnotation(line) }
        line = nil
        guard let route else {
            status.text = "Nenhuma rota salva · Posição Galileo indisponível"
            return
        }
        let points = route.shape.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }
        let annotation = MLNPolyline(coordinates: points, count: UInt(points.count))
        line = annotation
        map.addAnnotation(annotation)
        let padding = UIEdgeInsets(top: 36, left: 36, bottom: 60, right: 36)
        map.showAnnotations([annotation], edgePadding: padding, animated: false, completionHandler: nil)
        status.text = "Prévia da rota salva · Posição Galileo indisponível"
    }

    func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor {
        UIColor(red: 0, green: 0.43, blue: 0.52, alpha: 1)
    }

    func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat { 5 }
}
