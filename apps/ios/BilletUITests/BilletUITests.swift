import XCTest

/// Critical journeys against the mock API: run `pnpm mock-api` in `apps/ios` first.
@MainActor
final class BilletUITests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false }

    private func launch(emptyAccount: Bool = false) async throws {
        let reset = URL(string: "http://localhost:6701/mock/reset" + (emptyAccount ? "?empty" : ""))!
        do {
            _ = try await URLSession.shared.data(from: reset)
        } catch {
            throw XCTSkip("Mock API is not running on port 6701")
        }
        app.launchArguments = ["-reset"]
        app.launch()
        let name = app.textFields["identifier"]
        XCTAssertTrue(name.waitForExistence(timeout: 15))
        snap("login")
        name.tap()
        name.typeText("devt")
        app.secureTextFields["password"].tap()
        app.secureTextFields["password"].typeText("devt\n")
        // iOS offers to save the password; its sheet follows the device's language.
        let later = app.buttons.matching(NSPredicate(format: "label IN %@", ["Not Now", "Để sau", "Lúc khác"])).firstMatch
        if later.waitForExistence(timeout: 5) {
            later.tap()
            _ = later.waitForNonExistence(timeout: 5)
            sleep(1)
        }
    }

    private func snap(_ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    @discardableResult
    private func find(_ element: XCUIElement, line: UInt = #line) -> XCUIElement {
        XCTAssertTrue(element.waitForExistence(timeout: 8), "\(element) is missing", line: line)
        return element
    }
    private func button(_ label: String) -> XCUIElement { app.buttons[label].firstMatch }
    private func button(startingWith label: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", label)).firstMatch
    }
    private func button(containing label: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@", label)).firstMatch
    }
    /// Glass bars can swallow a tap that arrives while they settle, so press once more if nothing opened.
    private func press(_ control: XCUIElement, toShow result: XCUIElement) {
        find(control).tap()
        if !result.waitForExistence(timeout: 3), control.exists {
            control.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.2)
        }
        find(result)
    }
    private func open(tab: String) {
        let item = find(app.tabBars.buttons[tab].firstMatch)
        item.tap()
        for _ in 0..<3 {
            sleep(1)
            if item.isSelected { return }
            item.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.2)
        }
        XCTAssertTrue(item.isSelected, "Tab \(tab) did not open")
    }
    private func scroll(to element: XCUIElement) {
        for _ in 0..<8 where !element.isHittable { app.swipeUp(velocity: 700) }
    }

    func testCaptureEditAndDelete() async throws {
        try await launch()
        let sample = button(startingWith: "Dùng ảnh mẫu")
        press(button("capture"), toShow: sample)
        snap("camera")
        sample.tap()
        let amount = find(app.textFields["amount"])
        amount.typeText("45")
        snap("review-typing")
        find(button(containing: "45.000₫")).tap()
        snap("review")
        app.buttons["save-expense"].tap()

        let saved = find(button(containing: "45.000₫"))
        snap("journal-saved")
        saved.tap()
        find(button("Sửa"))
        snap("detail")
        button("Sửa").tap()
        let caption = find(app.textFields["caption"])
        caption.tap()
        caption.typeText("Trà đá")
        snap("edit")
        app.buttons["save-expense"].tap()
        find(app.staticTexts["Trà đá"])

        scroll(to: button("Xóa khoản chi"))
        button("Xóa khoản chi").tap()
        find(app.buttons["Xóa"]).tap()
        find(button("capture"))
        XCTAssertFalse(button(startingWith: "Trà đá").waitForExistence(timeout: 1))
    }

    func testBrowseSearchAndStatistics() async throws {
        try await launch()
        find(button("capture"))
        snap("journal")
        open(tab: "Bảng")
        find(app.navigationBars["Bảng khoảnh khắc"])
        snap("calendar")
        open(tab: "Thống kê")
        find(app.staticTexts["Tổng chi"])
        button("Tháng").tap()
        sleep(1)
        snap("statistics-month")
        app.swipeUp()
        snap("statistics-month-more")
        open(tab: "Nhật ký")

        find(button("Tìm kiếm")).tap()
        find(app.searchFields.firstMatch).typeText("pho")
        find(button(startingWith: "Phở bò"))
        snap("search")
        find(button("Lọc")).tap()
        find(button("Phở Thìn, 8 khoản"))
        find(button("Ăn uống")).tap()
        find(button(startingWith: "Xem 8 khoản"))
        snap("search-filter")
        button(startingWith: "Xem 8 khoản").tap()
        find(button("Lọc · 1"))
        find(button("Tháng này"))
        app.buttons["Tháng này"].swipeLeft()
        find(button("Chọn ngày…")).tap()
        find(app.staticTexts["Chạm ngày bắt đầu"])
        snap("search-dates")
    }

    func testSettings() async throws {
        try await launch()
        press(app.buttons["account"], toShow: button(containing: "Minh Anh"))
        snap("profile")

        button(startingWith: "Ngân sách tháng").tap()
        find(app.steppers.firstMatch)
        app.steppers.buttons.element(boundBy: 1).tap()
        find(button("Lưu ngày bắt đầu"))
        snap("settings-budget")
        scroll(to: button("Thêm hạn mức danh mục"))
        snap("settings-budget-more")
        button("Thêm hạn mức danh mục").tap()
        find(button("Mua sắm"))
        snap("settings-limit")
        button("Hủy").tap()
        button("Đóng").tap()

        for (row, name) in [
            ("Nhắc và tóm tắt", "reminder"), ("Quản lý danh mục", "categories"), ("Xuất dữ liệu", "export"), ("Về Billet", "about"),
        ] {
            let link = button(startingWith: row)
            scroll(to: link)
            link.tap()
            find(app.navigationBars[row])
            sleep(1)
            snap("settings-\(name)")
            if name == "categories" {
                button("Thêm danh mục").tap()
                find(app.textFields.firstMatch)
                snap("category-form")
                button("Hủy").tap()
            }
            find(app.navigationBars[row].buttons.firstMatch).tap()
        }
        snap("profile-more")
        app.swipeDown()
        let suggestions = button(startingWith: "Gợi ý tự động")
        scroll(to: suggestions)
        suggestions.tap()
        find(app.staticTexts["Gửi xe – Tòa A"])
        snap("suggestions")
        scroll(to: button("Thêm quy tắc"))
        button("Thêm quy tắc").tap()
        find(app.navigationBars["Quy tắc mới"])
        snap("rule-form")
    }

    func testFirstRun() async throws {
        try await launch(emptyAccount: true)
        for page in 1...3 {
            find(button("Bỏ qua"))
            sleep(1)
            snap("intro-\(page)")
            if button("Tiếp tục").exists { button("Tiếp tục").tap() }
        }
        button("Bỏ qua").tap()
        find(app.staticTexts["Chưa có khoản chi nào gần đây"])
        snap("journal-empty")
    }
}
