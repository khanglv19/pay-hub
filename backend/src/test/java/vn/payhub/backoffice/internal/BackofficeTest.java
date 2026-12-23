package vn.payhub.backoffice.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import tools.jackson.databind.json.JsonMapper;

import vn.payhub.backoffice.StaffProvisioning;
import vn.payhub.backoffice.StaffRole;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.Money;
import vn.payhub.support.IntegrationTest;
import vn.payhub.support.RecordingMailSender;
import vn.payhub.support.Wallets;

/** Đi qua HTTP bằng token thật của từng vai trò. */
@IntegrationTest
class BackofficeTest {

    private static final String PASSWORD = "NhanVien@123";

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    StaffProvisioning staff;
    @Autowired
    Ledger ledger;
    @Autowired
    Wallets wallets;
    @Autowired
    RecordingMailSender mail;

    private String admin;
    private String support;
    private String accountant;
    private String secondAccountant;

    @BeforeEach
    void signIn() throws Exception {
        String id = UUID.randomUUID().toString().substring(0, 8);
        admin = session("admin." + id, StaffRole.ADMIN);
        support = session("hotro." + id, StaffRole.SUPPORT);
        accountant = session("ketoan1." + id, StaffRole.ACCOUNTANT);
        secondAccountant = session("ketoan2." + id, StaffRole.ACCOUNTANT);
    }

    @Test
    void customersAndStaffCannotUseEachOthersDoors() throws Exception {
        UserInfo user = wallets.create(0);
        String customer = read(call(HttpMethod.POST, "/auth/login", null,
                Map.of("phone", user.phone(), "password", Wallets.PASSWORD)), "$.accessToken");
        assertThat(code(get("/admin/overview", customer))).isEqualTo("FORBIDDEN");
        assertThat(code(get("/wallet", admin))).isEqualTo("FORBIDDEN");
        assertThat(code(get("/admin/overview", null))).isEqualTo("UNAUTHENTICATED");
        assertThat(get("/admin/overview", support)).hasStatusOk();
        assertThat(code(get("/admin/staff", support))).isEqualTo("ROLE_NOT_ALLOWED");
        assertThat(code(get("/admin/audit-logs", accountant))).isEqualTo("ROLE_NOT_ALLOWED");
    }

    @Test
    void adjustmentNeedsASecondAccountant() throws Exception {
        UserInfo user = wallets.create(0);
        assertThat(post("/admin/adjustments", accountant, adjustment(user, "CREDIT", 70_000))).hasStatus(201);
        int id = this.<Integer>read(get("/admin/adjustments", accountant), "$[0].id");

        assertThat(code(decide(support, id, true))).isEqualTo("ROLE_NOT_ALLOWED");
        assertThat(code(decide(admin, id, true))).isEqualTo("ROLE_NOT_ALLOWED");
        assertThat(code(decide(accountant, id, true))).isEqualTo("SAME_PERSON");
        assertThat(balance(user)).isEqualTo(Money.ZERO);
        // Code có sai thì ràng buộc của Oracle vẫn chặn.
        assertThatThrownBy(() -> jdbc.sql("""
                UPDATE bo_adjustments SET status = 'APPROVED', decided_by = created_by WHERE id = :id""")
                .param("id", id).update()).hasMessageContaining("TWO_PEOPLE");

        assertThat(decide(secondAccountant, id, true)).hasStatus(204);
        assertThat(code(decide(secondAccountant, id, true))).isEqualTo("ALREADY_DECIDED");
        assertThat(balance(user)).isEqualTo(Money.of(70_000));

        String reference = read(get("/admin/transactions?q=" + user.phone(), support), "$[0].reference");
        MvcTestResult detail = get("/admin/transactions/" + reference, support);
        assertThat(this.<String>read(detail, "$.transaction.type")).isEqualTo("ADJUSTMENT");
        assertThat(this.<List<String>>read(detail, "$.journals[0].entries[*].account"))
                .containsExactly("FEE_REVENUE", "WALLET:" + user.id());
        assertThat(this.<List<String>>read(get("/admin/audit-logs", admin), "$[*].action"))
                .contains("CREATE_ADJUSTMENT", "APPROVE_ADJUSTMENT");
    }

    @Test
    void rejectedAdjustmentMovesNothing() throws Exception {
        UserInfo user = wallets.create(50_000);
        assertThat(post("/admin/adjustments", support, adjustment(user, "DEBIT", 50_000))).hasStatus(201);
        int id = this.<Integer>read(get("/admin/adjustments", support), "$[0].id");
        assertThat(decide(accountant, id, false)).hasStatus(204);
        assertThat(balance(user)).isEqualTo(Money.of(50_000));
    }

    @Test
    void customerReportsAProblemAndGetsAnAnswer() throws Exception {
        UserInfo user = wallets.create(100_000);
        UserInfo friend = wallets.create(0);
        UserInfo stranger = wallets.create(0);
        String token = customer(user);
        String reference = read(mvc.post().uri("/api/v1/transfers").header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(
                        Map.of("receiverPhone", friend.phone(), "amount", 10_000, "pin", Wallets.PIN)))
                .exchange(), "$.reference");
        Map<String, Object> report = Map.of("reference", reference, "message", "Tôi chuyển nhầm người");
        assertThat(post("/disputes", token, report)).hasStatus(201);
        assertThat(code(post("/disputes", token, report))).isEqualTo("DISPUTE_OPEN");
        assertThat(code(post("/disputes", customer(stranger), report))).isEqualTo("TRANSACTION_NOT_FOUND");

        List<Integer> ids = read(get("/admin/disputes", support), "$[?(@.transactionRef == '" + reference + "')].id");
        assertThat(post("/admin/disputes/" + ids.getFirst() + "/answer", support,
                Map.of("answer", "PayHub đã liên hệ người nhận."))).hasStatus(204);
        assertThat(this.<String>read(get("/disputes?reference=" + reference, token), "$[0].answer"))
                .isEqualTo("PayHub đã liên hệ người nhận.");
        Awaitility.await().untilAsserted(() -> assertThat(mail.sentTo(user.email()))
                .anyMatch(message -> message.getSubject().contains(reference)));
    }

    @Test
    void lockedStaffLosesAccessImmediately() throws Exception {
        int supportId = read(get("/admin/me", support), "$.id");
        assertThat(post("/admin/staff/" + supportId + "/lock", admin, Map.of("locked", true))).hasStatus(204);
        assertThat(code(get("/admin/overview", support))).isEqualTo("UNAUTHENTICATED");
        int adminId = read(get("/admin/me", admin), "$.id");
        assertThat(code(post("/admin/staff/" + adminId + "/lock", admin, Map.of("locked", true)))).isEqualTo("SELF_LOCK");
    }

    @Test
    void staffLocksAWalletAndAdminChangesAFee() throws Exception {
        UserInfo user = wallets.create(100_000);
        assertThat(post("/admin/wallets/" + user.id() + "/lock", support,
                Map.of("locked", true, "reason", "Khách báo mất điện thoại"))).hasStatus(204);
        assertThat(this.<Boolean>read(get("/admin/customers/" + user.id(), support), "$.locked")).isTrue();
        assertThat(this.<Boolean>read(get("/wallet", customer(user)), "$.locked")).isTrue();
        assertThat(this.<List<String>>read(get("/admin/customers?q=" + user.phone().substring(2), support), "$[*].phone"))
                .contains(user.phone());

        assertThat(code(call(HttpMethod.PUT, "/admin/fees/WITHDRAWAL", accountant,
                Map.of("fixedFee", 0, "rateBps", 0)))).isEqualTo("ROLE_NOT_ALLOWED");
        assertThat(call(HttpMethod.PUT, "/admin/fees/WITHDRAWAL", admin, Map.of("fixedFee", 3_000, "rateBps", 0)))
                .hasStatus(204);
        assertThat(code(call(HttpMethod.PUT, "/admin/fees/TOP_UP", admin, Map.of("fixedFee", 1, "rateBps", 0))))
                .isEqualTo("FEE_NOT_CONFIGURABLE");
    }

    @Test
    void stepUpWithOtpAndFaceLetsALargeTransferThroughAndTrustsTheDevice() throws Exception {
        UserInfo user = wallets.create(50_000_000);
        UserInfo friend = wallets.create(0);
        String token = customer(user);
        String device = UUID.randomUUID().toString();
        assertThat(code(transfer(token, friend, 3_000_000, device, null))).isEqualTo("STEP_UP_REQUIRED");

        String id = read(post("/step-ups", token,
                Map.of("type", "TRANSFER", "target", friend.phone(), "amount", 3_000_000)), "$.id");
        String otp = mail.lastCodeFor(user.email());
        assertThat(code(verify(token, id, otp, "SOMEONE_ELSE", device))).isEqualTo("FACE_MISMATCH");
        assertThat(code(verify(token, id, otp.equals("111111") ? "222222" : "111111", "OWNER", device)))
                .isEqualTo("OTP_INCORRECT");
        assertThat(verify(token, id, otp, "OWNER", device)).hasStatus(204);
        assertThat(transfer(token, friend, 3_000_000, device, id)).hasStatus(201);

        // Thiết bị đã tin cậy thì lần sau không hỏi nữa, máy khác vẫn hỏi.
        assertThat(transfer(token, friend, 3_000_000, device, null)).hasStatus(201);
        assertThat(code(transfer(token, friend, 3_000_000, "may-khac", null))).isEqualTo("STEP_UP_REQUIRED");
    }

    private MvcTestResult verify(String token, String id, String otp, String face, String device) {
        return mvc.post().uri("/api/v1/step-ups/" + id + "/verify").header("Authorization", "Bearer " + token)
                .header("X-Device-Id", device).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("otp", otp, "face", face))).exchange();
    }

    private MvcTestResult transfer(String token, UserInfo to, long amount, String device, String stepUp) {
        var request = mvc.post().uri("/api/v1/transfers").header("Authorization", "Bearer " + token)
                .header("X-Device-Id", device).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("receiverPhone", to.phone(), "amount", amount, "pin", Wallets.PIN)));
        return (stepUp == null ? request : request.header("X-Step-Up", stepUp)).exchange();
    }

    private static Map<String, Object> adjustment(UserInfo user, String direction, long amount) {
        return Map.of("phone", user.phone(), "direction", direction, "amount", amount, "counterpart", "FEE_REVENUE",
                "reason", "Bồi thường sự cố");
    }

    private MvcTestResult decide(String token, int id, boolean approve) {
        return post("/admin/adjustments/" + id + "/decide", token, Map.of("approve", approve));
    }

    private Money balance(UserInfo user) {
        return ledger.walletBalance(user.id());
    }

    private String customer(UserInfo user) throws Exception {
        return read(post("/auth/login", null, Map.of("phone", user.phone(), "password", Wallets.PASSWORD)), "$.accessToken");
    }

    private String session(String username, StaffRole role) throws Exception {
        staff.createIfMissing(username, "Nhân viên " + role, PASSWORD, role);
        return read(post("/admin/auth/login", null, Map.of("username", username, "password", PASSWORD)), "$.accessToken");
    }

    private MvcTestResult get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    private MvcTestResult post(String path, String token, Object body) {
        return call(HttpMethod.POST, path, token, body);
    }

    private MvcTestResult call(HttpMethod method, String path, String token, Object body) {
        var request = mvc.method(method).uri("/api/v1" + path);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return (token == null ? request : request.header("Authorization", "Bearer " + token)).exchange();
    }

    private String code(MvcTestResult result) throws Exception {
        return read(result, "$.code");
    }

    private <T> T read(MvcTestResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
    }
}
