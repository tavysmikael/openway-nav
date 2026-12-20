import XCTest

final class PlannerFlowTests: XCTestCase {
    func testTouchPlanningAndSavedRouteSimulation() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launch()

        XCTAssertTrue(app.staticTexts["Posição Galileo indisponível"].waitForExistence(timeout: 8))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.48, dy: 0.29)).tap()
        XCTAssertTrue(app.staticTexts["Toque no mapa para marcar o destino."].waitForExistence(timeout: 5))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.73, dy: 0.20)).tap()
        XCTAssertTrue(app.staticTexts["Origem e destino selecionados."].waitForExistence(timeout: 5))
        app.buttons["Calcular rota"].tap()

        let save = app.buttons["Salvar rota"]
        if !save.waitForExistence(timeout: 24), app.buttons["Tentar novamente"].exists {
            app.buttons["Tentar novamente"].tap()
        }
        XCTAssertTrue(save.waitForExistence(timeout: 24))
        save.tap()
        XCTAssertTrue(app.staticTexts["Rota salva neste aparelho."].exists)
        capture("rota-calculada", app: app)

        app.buttons["Limpar"].tap()
        let open = app.buttons["Abrir rota salva"]
        if !open.isHittable { app.scrollViews.firstMatch.swipeUp() }
        open.tap()
        let start = app.buttons["Iniciar simulação"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()
        XCTAssertTrue(app.staticTexts["Posição simulada · 10×"].exists)
        app.buttons["Pausar"].tap()
        XCTAssertTrue(app.staticTexts["Simulação pausada"].exists)
        capture("simulacao-pausada", app: app)
        app.buttons["Retomar"].tap()
        app.buttons["Encerrar"].tap()
        XCTAssertTrue(app.staticTexts["Posição Galileo indisponível"].exists)
    }

    private func capture(_ name: String, app: XCUIApplication) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
