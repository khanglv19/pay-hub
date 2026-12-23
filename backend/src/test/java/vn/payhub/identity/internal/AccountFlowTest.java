package vn.payhub.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import tools.jackson.databind.json.JsonMapper;

import vn.payhub.identity.UserInfo;
import vn.payhub.support.FakeBank;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.RecordingMailSender;
import vn.payhub.support.TestClock;
import vn.payhub.support.Wallets;

/** Đi qua HTTP như web sẽ gọi. */
@IntegrationTest
class AccountFlowTest {

    private static final String PASSWORD = "MatKhau123";

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    RecordingMailSender mail;
    @Autowired
    TestClock clock;
    @Autowired
    Wallets wallets;

    @Test
    void newCustomerCanOpenAWalletAndTransfer() throws Exception {
        String phone = wallets.nextPhone();
        String email = phone + "@test.local";
        assertStatus(register(phone, email), 202);
        assertThat(code(login(phone, PASSWORD))).isEqualTo("EMAIL_NOT_VERIFIED");

        String otp = mail.lastCodeFor(email);
        assertThat(code(verifyEmail(phone, otp.equals("111111") ? "222222" : "111111"))).isEqualTo("OTP_INCORRECT");
        String token = read(verifyEmail(phone, otp), "$.accessToken");

        assertThat(code(post("/kyc", token, kyc("079200000000")))).isEqualTo("KYC_REJECTED");
        assertStatus(post("/kyc", token, kyc("0792" + phone.substring(2))), 204);
        assertThat(code(post("/pin", token, Map.of("pin", "123456")))).isEqualTo("WEAK_PIN");
        assertStatus(post("/pin", token, Map.of("pin", "135790")), 204);
        assertThat(this.<String>read(get("/me", token), "$.status")).isEqualTo("PENDING_LINK");
        assertThat(code(topUp(token, 100_000, "135790"))).isEqualTo("ACCOUNT_NOT_ACTIVE");

        assertThat(code(post("/linked-accounts", token, Map.of("bankCode", "SONGHONG", "accountNo", "0000000000"))))
                .isEqualTo("NAME_MISMATCH");
        String linkRequest = read(post("/linked-accounts", token,
                Map.of("bankCode", "SONGHONG", "accountNo", phone + "77")), "$.requestId");
        assertThat(code(post("/linked-accounts/" + linkRequest + "/confirm", token, Map.of("otp", "111111"))))
                .isEqualTo("OTP_INCORRECT");
        assertStatus(post("/linked-accounts/" + linkRequest + "/confirm", token,
                Map.of("otp", FakeBank.LINK_OTP)), 204);
        assertThat(this.<String>read(get("/linked-account", token), "$.accountMasked")).startsWith("***").endsWith("77");

        MvcTestResult me = get("/me", token);
        assertThat(this.<String>read(me, "$.status")).isEqualTo("ACTIVE");
        assertThat(this.<String>read(me, "$.fullName")).isEqualTo("PHẠM THU HÀ");
        assertThat(this.<Integer>read(get("/wallet", token), "$.balance")).isZero();

        UserInfo friend = wallets.create(500_000);
        String friendToken = read(login(friend.phone(), Wallets.PASSWORD), "$.accessToken");
        assertThat(this.<String>read(get("/recipients?phone=" + phone, friendToken), "$.maskedName"))
                .isEqualTo("P*** T** HÀ");
        MvcTestResult transfer = mvc.post().uri("/api/v1/transfers")
                .header("Authorization", "Bearer " + friendToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("receiverPhone", phone, "amount", 50_000, "note", "ăn trưa",
                        "pin", Wallets.PIN)))
                .exchange();
        assertStatus(transfer, 201);
        assertThat(this.<Integer>read(get("/wallet", token), "$.balance")).isEqualTo(50_000);
        assertThat(this.<String>read(get("/transactions", token), "$.items[0].note")).isEqualTo("ăn trưa");
    }

    @Test
    void idNumberIsEncryptedAndCannotOpenTwoWallets() throws Exception {
        String idNumber = "001099123456";
        assertStatus(post("/kyc", verifiedToken(), kyc(idNumber)), 204);
        assertThat(code(post("/kyc", verifiedToken(), kyc(idNumber)))).isEqualTo("ID_NUMBER_USED");

        assertThat(jdbc.sql("SELECT id_number_enc || id_number_hash FROM id_kyc_profiles").query(String.class).list())
                .isNotEmpty().noneMatch(stored -> stored.contains(idNumber));
    }

    @Test
    void typoInEmailDoesNotLoseThePhoneNumber() throws Exception {
        String phone = wallets.nextPhone();
        register(phone, phone + "@sai.local");
        assertThat(code(register(phone, phone + "@dung.local"))).isEqualTo("TOO_MANY_REQUESTS");
        clock.advance(Duration.ofSeconds(61));
        assertStatus(register(phone, phone + "@dung.local"), 202);

        assertStatus(verifyEmail(phone, mail.lastCodeFor(phone + "@dung.local")), 200);
        assertThat(code(register(phone, phone + "@khac.local"))).isEqualTo("PHONE_TAKEN");
    }

    @Test
    void stolenRefreshTokenKillsTheWholeSession() throws Exception {
        UserInfo user = wallets.create(0);
        String first = read(login(user.phone(), Wallets.PASSWORD), "$.refreshToken");
        String second = read(refresh(first), "$.refreshToken");
        assertStatus(refresh(first), 200); // hai tab cùng làm mới

        clock.advance(Duration.ofSeconds(11));
        assertThat(code(refresh(first))).isEqualTo("SESSION_EXPIRED");
        assertThat(code(refresh(second))).isEqualTo("SESSION_EXPIRED");
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        UserInfo user = wallets.create(0);
        String token = read(login(user.phone(), Wallets.PASSWORD), "$.refreshToken");
        assertStatus(post("/auth/logout", null, Map.of("refreshToken", token)), 204);
        assertThat(code(refresh(token))).isEqualTo("SESSION_EXPIRED");
    }

    @Test
    void fiveWrongPasswordsLockTheLogin() throws Exception {
        UserInfo user = wallets.create(0);
        for (int i = 0; i < 5; i++) {
            assertThat(code(login(user.phone(), "sai-mat-khau"))).isEqualTo("BAD_CREDENTIALS");
        }
        assertThat(code(login(user.phone(), Wallets.PASSWORD))).isEqualTo("LOGIN_LOCKED");
    }

    @Test
    void lockedPinCanBeResetByOtp() throws Exception {
        UserInfo user = wallets.create(0);
        String token = read(login(user.phone(), Wallets.PASSWORD), "$.accessToken");
        assertStatus(post("/pin/reset-otp", token, Map.of()), 202);
        assertStatus(post("/pin/reset", token,
                Map.of("otp", mail.lastCodeFor(user.email()), "newPin", "908172")), 204);
        // Mã chỉ dùng được một lần.
        assertThat(code(post("/pin/reset", token,
                Map.of("otp", mail.lastCodeFor(user.email()), "newPin", "908173")))).isEqualTo("OTP_EXPIRED");
    }

    @Test
    void forgottenPasswordCanBeResetAndEndsOldSessions() throws Exception {
        UserInfo user = wallets.create(0);
        String oldSession = read(login(user.phone(), Wallets.PASSWORD), "$.refreshToken");
        for (int i = 0; i < 5; i++) {
            login(user.phone(), "sai-mat-khau");
        }
        assertStatus(post("/auth/password/reset-otp", null, Map.of("phone", user.phone())), 202);
        // Số chưa đăng ký cũng trả lời y như vậy.
        assertStatus(post("/auth/password/reset-otp", null, Map.of("phone", "0888888888")), 202);

        String otp = mail.lastCodeFor(user.email());
        assertThat(code(resetPassword(user.phone(), otp.equals("111111") ? "222222" : "111111")))
                .isEqualTo("OTP_INCORRECT");
        assertStatus(resetPassword(user.phone(), otp), 204);
        assertStatus(login(user.phone(), "MatKhauMoi1"), 200);
        assertThat(code(login(user.phone(), Wallets.PASSWORD))).isEqualTo("BAD_CREDENTIALS");
        clock.advance(Duration.ofSeconds(11));
        assertThat(code(refresh(oldSession))).isEqualTo("SESSION_EXPIRED");
    }

    private MvcTestResult resetPassword(String phone, String code) {
        return post("/auth/password/reset", null, Map.of("phone", phone, "code", code, "newPassword", "MatKhauMoi1"));
    }

    private MvcTestResult topUp(String token, long amount, String pin) {
        return mvc.post().uri("/api/v1/topups")
                .header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("amount", amount, "pin", pin)))
                .exchange();
    }

    @Test
    void errorsAreVietnameseProblemDetails() throws Exception {
        assertThat(code(get("/wallet", null))).isEqualTo("UNAUTHENTICATED");
        assertThat(code(post("/auth/login", null, Map.of("phone", "123", "password", "x")))).isEqualTo("INVALID_PHONE");
        assertThat(code(post("/auth/login", null, Map.of("phone", "")))).isEqualTo("INVALID_INPUT");
        UserInfo user = wallets.create(0);
        String token = read(login(user.phone(), Wallets.PASSWORD), "$.accessToken");
        assertThat(code(post("/transfers", token, Map.of()))).isIn("INVALID_INPUT", "INVALID_REQUEST");
    }

    private String verifiedToken() throws Exception {
        String phone = wallets.nextPhone();
        register(phone, phone + "@test.local");
        return read(verifyEmail(phone, mail.lastCodeFor(phone + "@test.local")), "$.accessToken");
    }

    private MvcTestResult register(String phone, String email) {
        return post("/auth/register", null,
                Map.of("phone", phone, "email", email, "fullName", "Phạm Thu Hà", "password", PASSWORD));
    }

    private MvcTestResult verifyEmail(String phone, String code) {
        return post("/auth/verify-email", null, Map.of("phone", phone, "code", code));
    }

    private MvcTestResult login(String phone, String password) {
        return post("/auth/login", null, Map.of("phone", phone, "password", password));
    }

    private MvcTestResult refresh(String token) {
        return post("/auth/refresh", null, Map.of("refreshToken", token));
    }

    private static Map<String, Object> kyc(String idNumber) {
        return Map.of("fullName", "Phạm  Thu Hà", "dateOfBirth", "2000-05-20", "idNumber", idNumber);
    }

    private MvcTestResult post(String path, String token, Object body) {
        var request = mvc.post().uri("/api/v1" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        return (token == null ? request : request.header("Authorization", "Bearer " + token)).exchange();
    }

    private MvcTestResult get(String path, String token) {
        var request = mvc.get().uri("/api/v1" + path);
        return (token == null ? request : request.header("Authorization", "Bearer " + token)).exchange();
    }

    private static void assertStatus(MvcTestResult result, int status) {
        assertThat(result).hasStatus(status);
    }

    private String code(MvcTestResult result) throws Exception {
        return read(result, "$.code");
    }

    private <T> T read(MvcTestResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), path);
    }
}
