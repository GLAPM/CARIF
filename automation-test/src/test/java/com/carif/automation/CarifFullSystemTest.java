package com.carif.automation;

import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.ITestResult;
import org.testng.Reporter;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Bộ kiểm thử End-to-End toàn hệ thống CAR:IF Exclusive Porsche & BMW Showroom.
 * Bao phủ 6 Test Groups: showroom, booking, register, auth, admin, security.
 * Hỗ trợ Cross-Browser (Chrome/Edge), Parallel Execution, Data-Driven (@DataProvider)
 * và tự động chụp ảnh màn hình vào test-output/screenshots/ khi test case FAILURE.
 */
public class CarifFullSystemTest {

    private static final Logger log = LoggerFactory.getLogger(CarifFullSystemTest.class);

    private static final String BASE_URL =
            System.getProperty("carif.baseUrl", "http://127.0.0.1:5500/frontend");
    private static final Duration EXPLICIT_WAIT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration PAGE_LOAD_TIMEOUT = Duration.ofSeconds(30);
    private static final Path SCREENSHOT_DIR = Paths.get("test-output", "screenshots");

    private static final ThreadLocal<WebDriver> DRIVER_TL = new ThreadLocal<>();
    private static final ThreadLocal<WebDriverWait> WAIT_TL = new ThreadLocal<>();
    private static final ThreadLocal<String> BROWSER_TL = new ThreadLocal<>();
    private static final ThreadLocal<String> LAST_BOOKING_NAME_TL = new ThreadLocal<>();

    @Parameters({"browser"})
    @BeforeClass(alwaysRun = true)
    public void setUp(@Optional("chrome") String browser) {
        String targetBrowser = (browser == null ? "chrome" : browser.trim().toLowerCase(Locale.ROOT));
        boolean headless = Boolean.parseBoolean(System.getProperty("headless", "false"));

        WebDriver driver;
        if ("edge".equals(targetBrowser)) {
            EdgeOptions options = new EdgeOptions();
            options.addArguments("--start-maximized", "--remote-allow-origins=*");
            if (headless) {
                options.addArguments("--headless=new", "--window-size=1920,1080");
            }
            driver = new EdgeDriver(options);
        } else if ("chrome".equals(targetBrowser)) {
            ChromeOptions options = new ChromeOptions();
            options.addArguments("--start-maximized", "--remote-allow-origins=*");
            if (headless) {
                options.addArguments("--headless=new", "--window-size=1920,1080");
            }
            driver = new ChromeDriver(options);
        } else {
            throw new IllegalArgumentException("Trình duyệt không được hỗ trợ: " + targetBrowser);
        }

        driver.manage().timeouts().implicitlyWait(Duration.ZERO);
        driver.manage().timeouts().pageLoadTimeout(PAGE_LOAD_TIMEOUT);

        DRIVER_TL.set(driver);
        WAIT_TL.set(new WebDriverWait(driver, EXPLICIT_WAIT_TIMEOUT));
        BROWSER_TL.set(targetBrowser);
        log.info("[{}] Khởi tạo WebDriver thành công (thread={})", targetBrowser, Thread.currentThread().getId());
    }

    @AfterMethod(alwaysRun = true)
    public void captureScreenshotOnFailure(ITestResult result) {
        if (result == null || result.getStatus() != ITestResult.FAILURE) {
            return;
        }
        WebDriver driver = DRIVER_TL.get();
        if (driver == null) {
            return;
        }
        try {
            Files.createDirectories(SCREENSHOT_DIR);
            String browser = BROWSER_TL.get() != null ? BROWSER_TL.get() : "unknown";
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
            String safeMethod = result.getMethod().getMethodName().replaceAll("[^a-zA-Z0-9_-]", "_");
            String fileName = safeMethod + "_" + browser + "_" + timestamp + ".png";
            Path targetPath = SCREENSHOT_DIR.resolve(fileName);

            File srcFile = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
            Files.copy(srcFile.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            String absPath = targetPath.toAbsolutePath().toString();
            log.error("[{}] FAILURE screenshot đã lưu tại: {}", browser, absPath);
            Reporter.log("<br><b>Failure Screenshot (" + browser + "):</b> <a href='file:///"
                    + absPath.replace("\\", "/") + "'>" + fileName + "</a><br>");
        } catch (IOException | RuntimeException ex) {
            log.warn("Không thể chụp ảnh màn hình lỗi: {}", ex.getMessage());
        }
    }

    @AfterClass(alwaysRun = true)
    public void tearDown() {
        WebDriver driver = DRIVER_TL.get();
        String browser = BROWSER_TL.get();
        if (driver != null) {
            try {
                driver.quit();
                log.info("[{}] Đã đóng WebDriver.", browser);
            } finally {
                DRIVER_TL.remove();
                WAIT_TL.remove();
                BROWSER_TL.remove();
                LAST_BOOKING_NAME_TL.remove();
            }
        }
    }

    // =========================================================================
    // GROUP 1: "showroom" — Trang chủ, Bộ lọc hãng xe/Tìm kiếm & Modal Sync
    // =========================================================================

    @Test(groups = {"showroom"}, priority = 1,
            description = "Group 1: Kiểm tra trang chủ, tìm kiếm/lọc Porsche & BMW và đồng bộ 100% Tên/Giá trong Modal")
    public void testShowroomCatalogFilterAndModalSync() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        // 1. Load trang chủ & kiểm tra hiển thị đầy đủ thương hiệu Porsche + BMW
        driver.get(BASE_URL + "/index.html");
        ensureVietnameseLanguage();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("fleet")));

        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("img[alt='Porsche Crest']"))).isDisplayed(), "Logo Porsche phải hiển thị.");
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//span[normalize-space()='PORSCHE']"))).isDisplayed(), "Chữ PORSCHE phải hiển thị.");
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("img[alt='BMW Emblem']"))).isDisplayed(), "Logo BMW phải hiển thị.");
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//span[normalize-space()='BMW']"))).isDisplayed(), "Chữ BMW phải hiển thị.");

        List<WebElement> featuredCards = driver.findElements(By.cssSelector("#fleet .fleet-card"));
        Assert.assertEquals(featuredCards.size(), 3, "Trang chủ phải hiển thị đủ 3 thẻ xe Porsche & BMW nổi bật.");

        // 2. Test Global Header Search trên index.html
        WebElement searchBtn = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("header.sticky-nav button[aria-label='Search']")));
        scrollAndClick(searchBtn);
        WebElement searchInput = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.id("globalHeaderSearchInput")));
        searchInput.sendKeys("BMW XM");
        WebElement searchResults = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.id("globalHeaderSearchResults")));
        wait.until(d -> searchResults.getText().contains("BMW XM"));
        Assert.assertTrue(searchResults.getText().contains("BMW XM (2026)"),
                "Kết quả tìm kiếm nhanh phải trả về BMW XM (2026).");
        scrollAndClick(wait.until(ExpectedConditions.elementToBeClickable(By.id("globalHeaderSearchCloseBtn"))));
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("globalSearchModal")));

        // 3. Mở Modal chi tiết của BMW XM (2026) và Porsche 911 GT3 (992), đối chiếu 100% Tên xe & Giá niêm yết
        verifyHomeCardModalMatch("BMW XM");
        verifyHomeCardModalMatch("Porsche 911 GT3");

        // 4. Test bộ lọc hãng xe (Porsche / BMW) & ô tìm kiếm trên trang danh mục fleet.html
        driver.get(BASE_URL + "/fleet.html");
        ensureVietnameseLanguage();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("fleetGridContainer")));

        WebElement porscheFilterBtn = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector(".fleet-filter-btn[data-filter='porsche']")));
        scrollAndClick(porscheFilterBtn);
        wait.until(d -> d.findElement(By.id("filteredCountBadge")).getText().contains("7"));
        Assert.assertTrue(driver.findElement(By.id("fleetGridContainer")).getText().contains("Porsche"),
                "Bộ lọc Porsche phải hiển thị danh sách xe Porsche.");

        WebElement bmwFilterBtn = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector(".fleet-filter-btn[data-filter='bmw']")));
        scrollAndClick(bmwFilterBtn);
        wait.until(d -> d.findElement(By.id("filteredCountBadge")).getText().contains("6"));
        Assert.assertTrue(driver.findElement(By.id("fleetGridContainer")).getText().contains("BMW XM"),
                "Bộ lọc BMW phải hiển thị BMW XM.");

        scrollAndClick(wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector(".fleet-filter-btn[data-filter='all']"))));
        WebElement fleetSearchInput = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("fleetSearchInput")));
        fleetSearchInput.clear();
        fleetSearchInput.sendKeys("911 Dakar");
        wait.until(d -> d.findElement(By.id("filteredCountBadge")).getText().contains("1"));
        Assert.assertTrue(driver.findElement(By.id("fleetGridContainer")).getText().contains("Porsche 911 Dakar"),
                "Tìm kiếm trên fleet.html phải lọc đúng Porsche 911 Dakar.");

        log.info("[{}] PASS Group 1 (showroom): Brands, Search/Filter & Modal sync verified.", BROWSER_TL.get());
    }

    // =========================================================================
    // GROUP 2: "booking" — Nghiệp vụ Báo giá & Đặt lịch xem xe tại đại lý
    // =========================================================================

    @Test(groups = {"booking"}, priority = 2,
            description = "Group 2: Điền đầy đủ form Nhận Báo Giá & Hẹn Xem Xe Tại Đại Lý và xác nhận lưu thành công")
    public void testDealerQuoteAndViewingAppointment() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/index.html");
        clearClientSession();
        ensureVietnameseLanguage();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("fleet")));

        By bmwXmQuoteBtn = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'BMW XM')]]"
                + "//button[contains(normalize-space(),'Báo Giá & Xem Xe')]");
        scrollAndClick(wait.until(ExpectedConditions.presenceOfElementLocated(bmwXmQuoteBtn)));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultationModal")));

        // Kiểm tra trường Mẫu Xe Đã Chọn đã điền & khóa readonly
        WebElement carReadonlyEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultCarReadonly")));
        Assert.assertEquals(carReadonlyEl.getAttribute("value").trim(), "BMW XM (2026)");
        Assert.assertNotNull(carReadonlyEl.getAttribute("readonly"), "Trường Mẫu Xe Đã Chọn phải ở trạng thái readonly.");

        String browserTag = (BROWSER_TL.get() != null ? BROWSER_TL.get() : "web").toUpperCase(Locale.ROOT);
        String uniqueSuffix = String.valueOf(System.currentTimeMillis()).substring(7);
        String customerName = "Khach VIP " + browserTag + " " + uniqueSuffix;
        String customerEmail = "carif.vip." + browserTag.toLowerCase(Locale.ROOT) + "." + uniqueSuffix + "@gmail.com";
        String tomorrowDate = LocalDate.now().plusDays(1).toString();
        String targetShowroom = "CAR:IF Đà Nẵng – 158 Nguyễn Văn Linh";

        typeClean(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultName"))), customerName);
        typeClean(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultPhone"))), "0905123456");
        typeClean(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultEmail"))), customerEmail);

        WebElement dateEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultDate")));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].value = arguments[1]; arguments[0].dispatchEvent(new Event('change', {bubbles:true}));",
                dateEl, tomorrowDate);

        Select showroomSelect = new Select(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultShowroom"))));
        showroomSelect.selectByValue(targetShowroom);

        typeClean(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultNotes"))),
                "Yêu cầu báo giá lăn bánh chi tiết và xem xe lúc 10:00 sáng.");

        WebElement submitBtn = wait.until(ExpectedConditions.elementToBeClickable(By.id("consultSubmitBtn")));
        scrollAndClick(submitBtn);

        // Xác nhận Modal đóng lại & Toast thông báo đặt lịch thành công (không có lỗi HTTP 400/500)
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("consultationModal")));
        WebElement toastEl = wait.until(d -> {
            List<WebElement> globalToasts = d.findElements(By.id("carifGlobalToast"));
            if (!globalToasts.isEmpty() && globalToasts.get(0).isDisplayed()
                    && !globalToasts.get(0).getText().isBlank()) {
                return globalToasts.get(0);
            }
            List<WebElement> appToasts = d.findElements(By.id("carifAppToast"));
            if (!appToasts.isEmpty() && appToasts.get(0).isDisplayed()
                    && !appToasts.get(0).getText().isBlank()) {
                return appToasts.get(0);
            }
            return null;
        });

        String toastText = toastEl.getText().trim();
        Assert.assertTrue(toastText.contains("Đã đặt lịch") || toastText.contains("TD-"),
                "Toast phải xác nhận đặt lịch thành công, thực tế: " + toastText);
        Assert.assertFalse(toastText.contains("400") || toastText.contains("500") || toastText.contains("Lỗi"),
                "Phản hồi không được chứa lỗi 400/500: " + toastText);

        LAST_BOOKING_NAME_TL.set(customerName);
        log.info("[{}] PASS Group 2 (booking): {} -> {}", BROWSER_TL.get(), customerName, toastText);
    }

    // =========================================================================
    // GROUP 3: "register" — Data-Driven Validation & Email OTP trên register.html
    // =========================================================================

    @DataProvider(name = "registerBoundaryCases")
    public Object[][] registerBoundaryProvider() {
        return new Object[][]{
                {"INVALID_EMAIL", "Nguyen Van A", "email-khong-hop-le", "0905123456", "CarifVip@2026"},
                {"INVALID_PHONE_ZERO", "Nguyen Van A", "vip.valid@gmail.com", "0000000000", "CarifVip@2026"},
                {"INVALID_PHONE_SHORT", "Nguyen Van A", "vip.valid@gmail.com", "123", "CarifVip@2026"},
                {"WEAK_PASSWORD_LT8", "Nguyen Van A", "vip.valid@gmail.com", "0905123456", "1234567"}
        };
    }

    @Test(dataProvider = "registerBoundaryCases", groups = {"register"}, priority = 3,
            description = "Group 3A: Data-Driven kiểm thử các ca biên Email sai, SĐT sai (0000000000, 123) và Mật khẩu < 8 ký tự")
    public void testRegisterValidationBoundaryCases(String caseType, String fullName, String email,
                                                    String phone, String password) {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/register.html");
        wait.until(ExpectedConditions.urlContains("signup.html"));
        ensureVietnameseOnAuthPage();

        WebElement nameEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupName")));
        WebElement emailEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupEmail")));
        WebElement phoneEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupPhone")));
        WebElement passEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupPassword")));
        WebElement btnSubmit = wait.until(ExpectedConditions.presenceOfElementLocated(By.id("btnSubmit")));

        typeClean(nameEl, fullName);
        typeClean(emailEl, email);
        typeClean(phoneEl, phone);
        typeClean(passEl, password);

        // Nút Đăng ký ngay luôn bị khóa cho tới khi xác thực OTP Gmail hợp lệ
        Assert.assertFalse(btnSubmit.isEnabled(), "Nút Đăng ký phải bị chặn khi chưa xác thực hợp lệ.");

        if ("INVALID_EMAIL".equals(caseType)) {
            scrollAndClick(wait.until(ExpectedConditions.elementToBeClickable(By.id("btnSendOtp"))));
            WebElement alertBox = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupAlert")));
            Assert.assertTrue(alertBox.getText().contains("Email") || alertBox.getText().contains("Gmail"),
                    "Phải hiển thị lỗi định dạng Email khi bấm Gửi OTP, thực tế: " + alertBox.getText());
            Assert.assertFalse(driver.findElement(By.id("otpVerificationBox")).isDisplayed(),
                    "Không được mở ô OTP khi Email sai định dạng.");
        } else if (caseType.startsWith("INVALID_PHONE")) {
            Object phoneError = ((JavascriptExecutor) driver).executeScript(
                    "try { window.CarifAuth.normalizeVietnamPhone(arguments[0]); return ''; } catch (e) { return e.message; }",
                    phone);
            String msg = String.valueOf(phoneError);
            Assert.assertTrue(msg.contains("Số điện thoại Việt Nam không hợp lệ"),
                    "SĐT không hợp lệ (" + phone + ") phải bị từ chối, thực tế: " + msg);
        } else if ("WEAK_PASSWORD_LT8".equals(caseType)) {
            WebElement strengthLabel = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("strengthLabel")));
            WebElement critLength = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("critLength")));
            Assert.assertEquals(strengthLabel.getText().trim(), "Yếu",
                    "Mật khẩu dưới 8 ký tự phải bị đánh giá là Yếu.");
            Assert.assertFalse(critLength.getAttribute("class").contains("text-emerald-600"),
                    "Tiêu chí Tối thiểu 8 ký tự không được sáng xanh khi mật khẩu < 8 ký tự.");
        }

        log.info("[{}] PASS Group 3A (register boundary): {}", BROWSER_TL.get(), caseType);
    }

    @Test(groups = {"register"}, priority = 4,
            description = "Group 3B: Bấm Gửi mã OTP với Email hợp lệ -> hiển thị ô nhập 6 số OTP và đồng hồ đếm ngược")
    public void testRegisterSendEmailOtpShowsInputAndCountdown() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/register.html");
        wait.until(ExpectedConditions.urlContains("signup.html"));
        ensureVietnameseOnAuthPage();

        String uniqueEmail = "carif.otp." + System.currentTimeMillis() + "@gmail.com";
        WebElement emailEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupEmail")));
        typeClean(emailEl, uniqueEmail);

        WebElement btnSendOtp = wait.until(ExpectedConditions.elementToBeClickable(By.id("btnSendOtp")));
        scrollAndClick(btnSendOtp);

        WebElement otpBox = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("otpVerificationBox")));
        WebElement otpInput = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupOtpCode")));
        WebElement countdownEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("otpCountdownText")));
        WebElement verifyBtn = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("btnVerifyOtp")));

        Assert.assertTrue(otpBox.isDisplayed(), "Khung nhập OTP 6 chữ số phải hiển thị.");
        Assert.assertTrue(otpInput.isDisplayed() && otpInput.isEnabled(), "Ô nhập mã OTP 6 số phải tương tác được.");
        Assert.assertEquals(otpInput.getAttribute("maxlength"), "6", "Ô OTP phải giới hạn 6 ký tự.");
        Assert.assertTrue(verifyBtn.isDisplayed(), "Nút Xác thực OTP phải hiển thị.");
        Assert.assertTrue(countdownEl.getText().contains("Gửi lại mã sau") || countdownEl.getText().contains("OTP hiệu lực"),
                "Phải hiển thị bộ đếm ngược gửi lại OTP, thực tế: " + countdownEl.getText());
        Assert.assertTrue(btnSendOtp.getText().contains("Gửi lại"),
                "Nút Gửi mã OTP phải chuyển sang đếm ngược Gửi lại (xs).");

        log.info("[{}] PASS Group 3B (register OTP): {} -> {}", BROWSER_TL.get(), uniqueEmail, countdownEl.getText());
    }

    // =========================================================================
    // GROUP 4: "auth" — Data-Driven Đăng nhập đa vai trò (4 Roles + Invalid)
    // =========================================================================

    @DataProvider(name = "loginMultiRoleCases")
    public Object[][] loginMultiRoleProvider() {
        return new Object[][]{
                {"admin.soc@carif.vn", "123456", true, "admin.html"},
                {"sales@carif.vn", "123456", true, "admin.html"},
                {"warehouse@carif.vn", "123456", true, "admin.html"},
                {"customer@carif.vn", "123456", true, "index.html"},
                {"sai.taikhoan@carif.vn", "000000", false, "login.html"}
        };
    }

    @Test(dataProvider = "loginMultiRoleCases", groups = {"auth"}, priority = 5,
            description = "Group 4: Data-Driven đăng nhập 4 vai trò RBAC và tài khoản sai mật khẩu")
    public void testMultiRoleLoginDataDriven(String email, String password, boolean expectSuccess, String expectedUrlPart) {
        performLogin(email, password);
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        if (expectSuccess) {
            wait.until(ExpectedConditions.urlContains(expectedUrlPart));
            String currentUrl = driver.getCurrentUrl();
            Assert.assertTrue(currentUrl.contains(expectedUrlPart),
                    "Tài khoản " + email + " phải điều hướng về " + expectedUrlPart + ", thực tế: " + currentUrl);

            Object token = ((JavascriptExecutor) driver).executeScript("return window.localStorage.getItem('carif_token');");
            Assert.assertNotNull(token, "JWT token phải được lưu vào localStorage.");
            Assert.assertFalse(String.valueOf(token).isBlank(), "JWT token không được rỗng.");
            log.info("[{}] PASS Group 4 (auth valid): {} -> {}", BROWSER_TL.get(), email, currentUrl);
        } else {
            WebElement alertBox = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("socLockAlert")));
            String upper = alertBox.getText().trim().toUpperCase(Locale.ROOT);
            Assert.assertTrue(alertBox.isDisplayed(), "Cảnh báo lỗi #socLockAlert phải hiển thị khi đăng nhập sai.");
            Assert.assertTrue(upper.contains("SAI") || upper.contains("LỖI") || upper.contains("KHÔNG CHÍNH XÁC"),
                    "Nội dung cảnh báo phải thông báo lỗi đăng nhập, thực tế: " + alertBox.getText());
            Assert.assertTrue(driver.getCurrentUrl().contains("login.html"),
                    "Đăng nhập sai phải giữ nguyên tại trang login.html.");
            log.info("[{}] PASS Group 4 (auth invalid blocked): {}", BROWSER_TL.get(), email);
        }
    }

    // =========================================================================
    // GROUP 5: "admin" — Kiểm thử Quản trị & Đồng bộ dữ liệu trên admin.html
    // =========================================================================

    @Test(groups = {"admin"}, priority = 6,
            description = "Group 5: Đăng nhập Super Admin, chuyển đổi các tab và xác nhận dữ liệu MySQL/Spring Boot đồng bộ đầy đủ")
    public void testAdminPortalTabsAndDataSync() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        performLogin("admin.soc@carif.vn", "123456");
        wait.until(ExpectedConditions.urlContains("admin.html"));

        // Chờ đồng bộ API Spring Boot hoàn tất trên trang admin.html
        WebElement syncStatusEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("dashSyncStatus")));
        wait.until(d -> {
            String txt = d.findElement(By.id("dashSyncStatus")).getText();
            return txt.contains("MYSQL") && !txt.contains("Đang đồng bộ trực tiếp");
        });
        Assert.assertFalse(syncStatusEl.getText().contains("Mất kết nối"),
                "Admin phải kết nối Backend Spring Boot thành công: " + syncStatusEl.getText());

        // Tab 1: Khách hàng / Users (tab "customers")
        clickAdminSidebarTab("customers", "view-customers");
        wait.until(d -> !d.findElements(By.cssSelector("#customerTableBody tr")).isEmpty());
        wait.until(d -> !d.findElements(By.cssSelector("#staffTableBody tr")).isEmpty());
        String staffTableText = driver.findElement(By.id("staffTableBody")).getText();
        Assert.assertTrue(staffTableText.contains("admin.soc@carif.vn"),
                "Bảng quản trị tài khoản phải hiển thị dữ liệu thật từ bảng users MySQL.");

        // Tab 2: Lịch hẹn & Báo giá (tab "testdrive" + "quotes")
        clickAdminSidebarTab("testdrive", "view-testdrive");
        wait.until(d -> !d.findElements(By.cssSelector("#testDriveTableBody tr")).isEmpty());
        String tdTableText = driver.findElement(By.id("testDriveTableBody")).getText();
        String expectedBookedName = LAST_BOOKING_NAME_TL.get();
        if (expectedBookedName != null && !expectedBookedName.isBlank()) {
            Assert.assertTrue(tdTableText.contains(expectedBookedName),
                    "Đơn hẹn xem xe vừa tạo ở Group 2 (" + expectedBookedName + ") phải đồng bộ ngay lên admin.html!");
        }

        clickAdminSidebarTab("quotes", "view-quotes");
        List<WebElement> quoteOptions = driver.findElements(By.cssSelector("#quoteCarSelect option"));
        Assert.assertTrue(quoteOptions.size() >= 2,
                "Tab Báo giá & Lăn bánh phải tải danh mục mẫu xe từ Spring Boot.");

        // Tab 3: Kho xe VIN (tab "inventory")
        clickAdminSidebarTab("inventory", "view-inventory");
        wait.until(d -> !d.findElements(By.cssSelector("#productTableBody tr")).isEmpty());
        String invText = driver.findElement(By.id("productTableBody")).getText();
        Assert.assertFalse(invText.contains("Đang tải danh sách xe VIN"),
                "Bảng Kho xe VIN phải tải xong dữ liệu từ MySQL.");

        // Tab 4: SOC Security (tab "soc")
        clickAdminSidebarTab("soc", "view-soc");
        wait.until(d -> !d.findElements(By.cssSelector("#socEventsTableBody tr")).isEmpty());
        String socText = driver.findElement(By.id("socEventsTableBody")).getText();
        Assert.assertFalse(socText.contains("Đang kết nối Spring Boot SIEM API"),
                "Bảng sự kiện SIEM phải tải xong dữ liệu từ security_events.");

        scrollAndClick(wait.until(ExpectedConditions.elementToBeClickable(By.id("socTabBtn_accounts"))));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("socSubView_accounts")));
        Assert.assertFalse(driver.findElements(By.cssSelector("#socAccountsTableBody tr")).isEmpty(),
                "Sub-tab Kiểm soát Tài khoản SOC phải có dữ liệu tài khoản.");

        log.info("[{}] PASS Group 5 (admin): All 4 Admin tabs & Group 2 appointment sync verified.", BROWSER_TL.get());
    }

    // =========================================================================
    // GROUP 6: "security" — Kiểm thử phân quyền RBAC & Chặn truy cập trái phép
    // =========================================================================

    @Test(groups = {"security"}, priority = 7,
            description = "Group 6A: Khách vãng lai chưa đăng nhập truy cập admin.html phải bị chặn và đá về login.html hoặc 403.html")
    public void testGuestBlockedFromAdminPortal() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/index.html");
        clearClientSession();

        driver.get(BASE_URL + "/admin.html");
        wait.until(ExpectedConditions.or(
                ExpectedConditions.urlContains("403.html"),
                ExpectedConditions.urlContains("login.html")
        ));

        String redirectedUrl = driver.getCurrentUrl();
        Assert.assertFalse(redirectedUrl.contains("admin.html"),
                "Khách chưa đăng nhập không được phép truy cập admin.html: " + redirectedUrl);
        Assert.assertTrue(redirectedUrl.contains("403.html") || redirectedUrl.contains("login.html"),
                "Phải điều hướng sang 403.html hoặc login.html, thực tế: " + redirectedUrl);

        log.info("[{}] PASS Group 6A (security guest blocked): {}", BROWSER_TL.get(), redirectedUrl);
    }

    @Test(groups = {"security"}, priority = 8,
            description = "Group 6B: Tài khoản CUSTOMER (customer@carif.vn) cố mở admin.html phải bị chặn tuyệt đối về 403.html")
    public void testCustomerBlockedFromAdminRbac() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        performLogin("customer@carif.vn", "123456");
        wait.until(ExpectedConditions.urlContains("index.html"));

        driver.get(BASE_URL + "/admin.html");
        wait.until(ExpectedConditions.urlContains("403.html"));

        String blockedUrl = driver.getCurrentUrl();
        Assert.assertFalse(blockedUrl.contains("admin.html"),
                "Tài khoản CUSTOMER phải bị đá khỏi admin.html, thực tế: " + blockedUrl);
        Assert.assertTrue(blockedUrl.contains("403.html"),
                "Tài khoản CUSTOMER truy cập trái phép phải chuyển về 403.html, thực tế: " + blockedUrl);
        WebElement codeEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".code")));
        Assert.assertEquals(codeEl.getText().trim(), "403", "Trang 403.html phải hiển thị mã lỗi 403.");

        log.info("[{}] PASS Group 6B (security CUSTOMER -> 403.html): {}", BROWSER_TL.get(), blockedUrl);
    }

    // =========================================================================
    // PRIVATE HELPERS
    // =========================================================================

    private WebDriver getDriver() {
        return DRIVER_TL.get();
    }

    private WebDriverWait getWait() {
        return WAIT_TL.get();
    }

    private void verifyHomeCardModalMatch(String carKeyword) {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        By cardTitleBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'" + carKeyword + "')]]//h3");
        By cardPriceBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'" + carKeyword + "')]]"
                + "//span[contains(@class,'whitespace-nowrap')]");
        By quoteBtnBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'" + carKeyword + "')]]"
                + "//button[contains(normalize-space(),'Báo Giá & Xem Xe')]");

        String outerName = wait.until(ExpectedConditions.visibilityOfElementLocated(cardTitleBy)).getText().trim();
        String outerPrice = wait.until(ExpectedConditions.visibilityOfElementLocated(cardPriceBy)).getText().trim();
        scrollAndClick(wait.until(ExpectedConditions.presenceOfElementLocated(quoteBtnBy)));

        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultationModal")));
        String modalTitle = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultPreviewTitle"))).getText().trim();
        String modalPrice = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultPreviewPrice"))).getText().trim();
        String modalReadonly = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultCarReadonly")))
                .getAttribute("value").trim();

        Assert.assertEquals(modalTitle, outerName, "Tên xe trong Modal phải khớp 100% với thẻ ngoài Showroom (" + carKeyword + ").");
        Assert.assertEquals(modalReadonly, outerName, "Ô Mẫu Xe Đã Chọn phải khớp 100% với thẻ ngoài Showroom.");
        Assert.assertEquals(modalPrice, outerPrice, "Giá niêm yết trong Modal phải khớp 100% với thẻ ngoài Showroom.");

        WebElement closeBtn = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("#consultationModal button[onclick='closeConsultationModal()']")));
        scrollAndClick(closeBtn);
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("consultationModal")));
    }

    private void clickAdminSidebarTab(String tabName, String viewSectionId) {
        WebDriverWait wait = getWait();
        WebElement tabBtn = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("#navTabs button[data-tab='" + tabName + "']")));
        scrollAndClick(tabBtn);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id(viewSectionId)));
    }

    private void performLogin(String email, String password) {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/login.html");
        clearClientSession();
        driver.navigate().refresh();

        WebElement emailInput = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("loginIdentifier")));
        WebElement passwordInput = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("loginPassword")));
        WebElement submitButton = wait.until(
                ExpectedConditions.elementToBeClickable(By.cssSelector("button#submitBtn[type='submit']")));

        typeClean(emailInput, email);
        typeClean(passwordInput, password);
        scrollAndClick(submitButton);
    }

    private void ensureVietnameseLanguage() {
        WebDriver driver = getDriver();
        List<WebElement> viBtns = driver.findElements(By.id("btnLangVi"));
        if (!viBtns.isEmpty()) {
            String cls = String.valueOf(viBtns.get(0).getAttribute("class"));
            if (!cls.contains("active")) {
                scrollAndClick(viBtns.get(0));
            }
        }
    }

    private void ensureVietnameseOnAuthPage() {
        ensureVietnameseLanguage();
    }

    private void clearClientSession() {
        WebDriver driver = getDriver();
        driver.manage().deleteAllCookies();
        ((JavascriptExecutor) driver).executeScript(
                "try { window.localStorage.clear(); window.sessionStorage.clear(); } catch (e) {}");
    }

    private void typeClean(WebElement el, String value) {
        // Kích hoạt focus trước để gỡ thuộc tính readonly (signupEmail/signupPassword dùng onfocus removeAttribute)
        scrollAndClick(el);
        ((JavascriptExecutor) getDriver()).executeScript("arguments[0].removeAttribute('readonly');", el);
        el.clear();
        el.sendKeys(value);
    }

    private void scrollAndClick(WebElement element) {
        WebDriver driver = getDriver();
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block: 'center', inline: 'nearest'});", element);
        try {
            getWait().until(ExpectedConditions.elementToBeClickable(element)).click();
        } catch (ElementClickInterceptedException ex) {
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
        }
    }
}
