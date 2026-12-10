package com.carif.automation;

import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * Bộ kiểm thử tự động End-to-End cho hệ thống CAR:IF Exclusive Porsche & BMW Showroom.
 * Áp dụng chuẩn Bài 5 & Bài 6: Locator (ID, CSS Selector, XPath), Explicit Wait,
 * Data-Driven Testing (@DataProvider), Test Groups, Cross-Browser & Parallel Execution.
 */
public class CarifShowroomTest {

    private static final Logger log = LoggerFactory.getLogger(CarifShowroomTest.class);

    private static final String BASE_URL =
            System.getProperty("carif.baseUrl", "http://127.0.0.1:5500/frontend");
    private static final Duration EXPLICIT_WAIT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration PAGE_LOAD_TIMEOUT = Duration.ofSeconds(30);

    private static final ThreadLocal<WebDriver> DRIVER_TL = new ThreadLocal<>();
    private static final ThreadLocal<WebDriverWait> WAIT_TL = new ThreadLocal<>();
    private static final ThreadLocal<String> BROWSER_TL = new ThreadLocal<>();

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

    @AfterClass(alwaysRun = true)
    public void tearDown() {
        WebDriver driver = DRIVER_TL.get();
        String browser = BROWSER_TL.get();
        if (driver != null) {
            try {
                driver.quit();
                log.info("[{}] Đã đóng WebDriver sạch sẽ.", browser);
            } finally {
                DRIVER_TL.remove();
                WAIT_TL.remove();
                BROWSER_TL.remove();
            }
        }
    }

    // =========================================================================
    // TEST GROUP: "showroom" (XPath & CSS Selector)
    // =========================================================================

    @Test(groups = {"showroom"}, priority = 1,
            description = "Kiểm tra hiển thị 2 thương hiệu Porsche & BMW và đồng bộ dữ liệu Modal Báo Giá & Xem Xe")
    public void testShowroomBrandsAndQuoteModal() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/index.html");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("fleet")));

        // 1. Xác nhận thương hiệu Porsche & BMW bằng CSS Selector và XPath
        WebElement porscheCrest = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector("img[alt='Porsche Crest']")));
        WebElement porscheWordmark = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.xpath("//span[normalize-space()='PORSCHE']")));
        WebElement bmwEmblem = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector("img[alt='BMW Emblem']")));
        WebElement bmwWordmark = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.xpath("//span[normalize-space()='BMW']")));

        Assert.assertTrue(porscheCrest.isDisplayed(), "Logo Porsche phải hiển thị.");
        Assert.assertTrue(porscheWordmark.isDisplayed(), "Tên thương hiệu PORSCHE phải hiển thị.");
        Assert.assertTrue(bmwEmblem.isDisplayed(), "Logo BMW phải hiển thị.");
        Assert.assertTrue(bmwWordmark.isDisplayed(), "Tên thương hiệu BMW phải hiển thị.");

        List<WebElement> fleetCards = driver.findElements(By.cssSelector("#fleet .fleet-card"));
        Assert.assertEquals(fleetCards.size(), 3, "Khu vực đội xe nổi bật phải có 3 thẻ xe Porsche & BMW.");

        // 2. Lấy tên xe & giá niêm yết thực tế trên thẻ BMW XM (2026) rồi dùng XPath bấm nút "Báo Giá & Xem Xe"
        By xmTitleBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'BMW XM')]]//h3");
        By xmPriceBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'BMW XM')]]"
                + "//span[contains(@class,'whitespace-nowrap')]");
        By xmQuoteBtnBy = By.xpath("//div[contains(@class,'fleet-card')][.//h3[contains(normalize-space(),'BMW XM')]]"
                + "//button[contains(normalize-space(),'Báo Giá & Xem Xe')]");

        String cardCarName = wait.until(ExpectedConditions.visibilityOfElementLocated(xmTitleBy)).getText().trim();
        String cardCarPrice = wait.until(ExpectedConditions.visibilityOfElementLocated(xmPriceBy)).getText().trim();
        WebElement quoteBtn = wait.until(ExpectedConditions.presenceOfElementLocated(xmQuoteBtnBy));
        scrollAndClick(quoteBtn);

        // 3. Kiểm tra Modal chi tiết hiển thị khớp 100% Tên xe & Giá niêm yết
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultationModal")));
        String modalPreviewTitle = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.id("consultPreviewTitle"))).getText().trim();
        String modalPreviewPrice = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.id("consultPreviewPrice"))).getText().trim();
        String modalReadonlyCar = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.id("consultCarReadonly"))).getAttribute("value").trim();

        Assert.assertEquals(modalPreviewTitle, cardCarName,
                "Tên xe trên thẻ xem trước trong Modal phải khớp với thẻ xe ngoài Showroom.");
        Assert.assertEquals(modalReadonlyCar, cardCarName,
                "Ô Mẫu Xe Đã Chọn (readonly) trong Modal phải khớp chính xác với tên xe đã bấm.");
        Assert.assertEquals(modalPreviewPrice, cardCarPrice,
                "Giá niêm yết trong Modal phải khớp với giá niêm yết trên thẻ xe.");
        Assert.assertTrue(
                wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("select#consultShowroom"))).isDisplayed(),
                "Dropdown chọn Đại lý / Showroom phải hiển thị trong Modal.");
        Assert.assertTrue(
                wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("consultSubmitBtn"))).isDisplayed(),
                "Nút Gửi Yêu Cầu Báo Giá & Đặt Lịch Hẹn phải hiển thị.");

        log.info("[{}] PASS showroom modal: {} - {}", BROWSER_TL.get(), modalPreviewTitle, modalPreviewPrice);
    }

    // =========================================================================
    // TEST GROUP: "auth" (Data-Driven Testing với @DataProvider)
    // =========================================================================

    @DataProvider(name = "loginCredentials")
    public Object[][] loginCredentialsProvider() {
        return new Object[][]{
                {"admin.soc@carif.vn", "123456", true, "admin.html"},
                {"customer@carif.vn", "123456", true, "index.html"},
                {"sai@carif.vn", "000000", false, "login.html"}
        };
    }

    @Test(dataProvider = "loginCredentials", groups = {"auth"}, priority = 2,
            description = "Data-Driven kiểm thử đăng nhập hợp lệ (chuyển hướng đúng RBAC) và sai mật khẩu (bị chặn)")
    public void testLoginDataDriven(String email, String password, boolean expectSuccess, String expectedUrlPart) {
        performLogin(email, password);
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        if (expectSuccess) {
            wait.until(ExpectedConditions.urlContains(expectedUrlPart));
            String currentUrl = driver.getCurrentUrl();
            Assert.assertTrue(currentUrl.contains(expectedUrlPart),
                    "Đăng nhập thành công với " + email + " phải chuyển hướng tới " + expectedUrlPart + ", thực tế: " + currentUrl);

            Object token = ((JavascriptExecutor) driver).executeScript("return window.localStorage.getItem('carif_token');");
            Assert.assertNotNull(token, "JWT token phải được lưu vào localStorage sau khi đăng nhập.");
            Assert.assertFalse(String.valueOf(token).isBlank(), "JWT token không được rỗng.");
            log.info("[{}] PASS auth (valid): {} -> {}", BROWSER_TL.get(), email, currentUrl);
        } else {
            WebElement errorAlert = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("socLockAlert")));
            String alertText = errorAlert.getText().trim();
            String upperAlert = alertText.toUpperCase(Locale.ROOT);

            Assert.assertTrue(errorAlert.isDisplayed(), "Khung cảnh báo lỗi #socLockAlert phải hiển thị khi sai thông tin.");
            Assert.assertFalse(alertText.isEmpty(), "Thông báo lỗi đăng nhập không được rỗng.");
            Assert.assertTrue(
                    upperAlert.contains("SAI") || upperAlert.contains("LỖI") || upperAlert.contains("KHÓA")
                            || upperAlert.contains("KHÔNG CHÍNH XÁC"),
                    "Nội dung cảnh báo phải thể hiện lỗi xác thực, thực tế: " + alertText);
            Assert.assertTrue(driver.getCurrentUrl().contains("login.html"),
                    "Tài khoản sai mật khẩu phải bị giữ lại tại login.html.");
            log.info("[{}] PASS auth (invalid blocked): {} -> {}", BROWSER_TL.get(), email, alertText);
        }
    }

    @Test(groups = {"auth"}, priority = 3,
            description = "Kiểm tra điều hướng register.html -> signup.html và đầy đủ Locator form đăng ký OTP")
    public void testRegisterPageLocators() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        driver.get(BASE_URL + "/register.html");
        wait.until(ExpectedConditions.urlContains("signup.html"));

        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupForm"))).isDisplayed());
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupName"))).isDisplayed());
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupEmail"))).isDisplayed());
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("btnSendOtp"))).isDisplayed());
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupPhone"))).isDisplayed());
        Assert.assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("signupPassword"))).isDisplayed());

        log.info("[{}] PASS register -> signup locators verified.", BROWSER_TL.get());
    }

    // =========================================================================
    // TEST GROUP: "security" (Kiểm thử phân quyền RBAC)
    // =========================================================================

    @Test(groups = {"security"}, priority = 4,
            description = "Khách hàng (CUSTOMER) truy cập trực tiếp admin.html phải bị RBAC chặn và đá về 403.html hoặc login.html")
    public void testCustomerBlockedFromAdminRbac() {
        WebDriver driver = getDriver();
        WebDriverWait wait = getWait();

        performLogin("customer@carif.vn", "123456");
        wait.until(ExpectedConditions.urlContains("index.html"));

        // Cố tình truy cập trái phép vào trang Quản trị Back-Office
        driver.get(BASE_URL + "/admin.html");

        wait.until(ExpectedConditions.or(
                ExpectedConditions.urlContains("403.html"),
                ExpectedConditions.urlContains("login.html")
        ));

        String blockedUrl = driver.getCurrentUrl();
        Assert.assertFalse(blockedUrl.contains("admin.html"),
                "Tài khoản CUSTOMER không được phép ở lại admin.html, URL thực tế: " + blockedUrl);
        Assert.assertTrue(blockedUrl.contains("403.html") || blockedUrl.contains("login.html"),
                "Hệ thống phải chuyển hướng tài khoản không đủ quyền về 403.html hoặc login.html.");

        if (blockedUrl.contains("403.html")) {
            WebElement codeEl = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".code")));
            Assert.assertEquals(codeEl.getText().trim(), "403", "Trang 403.html phải hiển thị mã trạng thái 403.");
        }

        log.info("[{}] PASS security RBAC guard: customer@carif.vn bị chặn tại {}", BROWSER_TL.get(), blockedUrl);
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

        emailInput.clear();
        emailInput.sendKeys(email);
        passwordInput.clear();
        passwordInput.sendKeys(password);
        scrollAndClick(submitButton);
    }

    private void clearClientSession() {
        WebDriver driver = getDriver();
        driver.manage().deleteAllCookies();
        ((JavascriptExecutor) driver).executeScript(
                "try { window.localStorage.clear(); window.sessionStorage.clear(); } catch (e) {}");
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
