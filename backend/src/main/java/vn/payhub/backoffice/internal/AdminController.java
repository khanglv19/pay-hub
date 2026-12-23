package vn.payhub.backoffice.internal;

import static vn.payhub.backoffice.StaffRole.ACCOUNTANT;
import static vn.payhub.backoffice.StaffRole.ADMIN;
import static vn.payhub.backoffice.StaffRole.SUPPORT;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.backoffice.StaffRole;
import vn.payhub.bankgateway.BankGateway;
import vn.payhub.bankgateway.LinkedAccount;
import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.AccountRef.SystemAccount;
import vn.payhub.ledger.Ledger;
import vn.payhub.ledger.LedgerAudit;
import vn.payhub.payment.PaymentOperations;
import vn.payhub.payment.TransactionType;
import vn.payhub.reconciliation.Reconciliation;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.CurrentUserId;
import vn.payhub.shared.Money;

/** Mọi đường dẫn ở đây cần token nhân viên; vai trò được kiểm tra trong từng việc. */
@RestController
@RequestMapping("/api/v1/admin")
class AdminController {

    record LoginRequest(@NotBlank(message = "Vui lòng nhập tên đăng nhập.") String username,
            @NotBlank(message = "Vui lòng nhập mật khẩu.") String password) {
    }

    record Overview(Money walletTotal, Money bankEscrow, Money payoutClearing, Money feeRevenue, int needsReview,
            int openDisputes, int pendingAdjustments, long openMismatches, Reconciliation.Run lastRun,
            List<PaymentOperations.DayTotal> days) {
    }

    record TransactionDetail(PaymentOperations.TransactionRecord transaction, List<LedgerAudit.JournalView> journals) {
    }

    record CustomerDetail(UserInfo user, Money balance, boolean locked, LinkedAccount bank,
            List<PaymentOperations.TransactionRecord> transactions) {
    }

    record LockRequest(boolean locked, @NotBlank(message = "Vui lòng ghi lý do.") @Size(max = 200) String reason) {
    }

    record AnswerRequest(@NotBlank(message = "Vui lòng nhập câu trả lời.") @Size(max = 1000) String answer) {
    }

    record ReconcileRequest(@NotNull(message = "Vui lòng chọn ngày.") LocalDate date) {
    }

    record ResolveRequest(@NotBlank(message = "Vui lòng ghi cách xử lý.") @Size(max = 200) String resolution) {
    }

    record AdjustmentRequest(@NotBlank(message = "Vui lòng nhập số điện thoại khách.") String phone,
            @NotNull Adjustments.Direction direction, @NotNull(message = "Vui lòng nhập số tiền.") Money amount,
            @NotNull Adjustments.Counterpart counterpart,
            @NotBlank(message = "Vui lòng ghi lý do.") @Size(max = 200, message = "Lý do dài tối đa 200 ký tự.")
            String reason, Long mismatchId) {
    }

    record DecideRequest(boolean approve) {
    }

    record FeeRequest(@NotNull(message = "Vui lòng nhập phí cố định.") Money fixedFee,
            @Min(value = 0, message = "Tỷ lệ phí không hợp lệ.") @Max(value = 1000, message = "Tỷ lệ phí tối đa 10%.")
            int rateBps) {
    }

    record StaffRequest(
            @NotNull @Pattern(regexp = "[a-z0-9.]{3,30}", message = "Tên đăng nhập gồm 3 đến 30 chữ thường, số hoặc dấu chấm.")
            String username,
            @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 100) String fullName,
            @NotNull @Size(min = 10, max = 72, message = "Mật khẩu nhân viên dài từ 10 đến 72 ký tự.") String password,
            @NotNull StaffRole role) {
    }

    record LockStaffRequest(boolean locked) {
    }

    private static final int PAGE = 50;

    private final StaffService staff;
    private final AuditLog audit;
    private final Adjustments adjustments;
    private final Disputes disputes;
    private final PaymentOperations payments;
    private final Reconciliation reconciliation;
    private final LedgerAudit ledgerAudit;
    private final Ledger ledger;
    private final UserDirectory users;
    private final BankGateway bank;
    private final TransactionTemplate transaction;

    AdminController(StaffService staff, AuditLog audit, Adjustments adjustments, Disputes disputes,
            PaymentOperations payments, Reconciliation reconciliation, LedgerAudit ledgerAudit, Ledger ledger,
            UserDirectory users, BankGateway bank, TransactionTemplate transaction) {
        this.staff = staff;
        this.audit = audit;
        this.adjustments = adjustments;
        this.disputes = disputes;
        this.payments = payments;
        this.reconciliation = reconciliation;
        this.ledgerAudit = ledgerAudit;
        this.ledger = ledger;
        this.users = users;
        this.bank = bank;
        this.transaction = transaction;
    }

    @PostMapping("/auth/login")
    StaffService.StaffSession login(@Valid @RequestBody LoginRequest request) {
        return staff.login(request.username().strip(), request.password());
    }

    @GetMapping("/me")
    StaffService.Staff me(@CurrentUserId Long staffId) {
        return staff.require(staffId);
    }

    @GetMapping("/overview")
    Overview overview(@CurrentUserId Long staffId) {
        staff.require(staffId);
        List<Reconciliation.Run> runs = reconciliation.latestRuns(1);
        return new Overview(ledgerAudit.walletTotal(), ledgerAudit.systemBalance(SystemAccount.BANK_ESCROW),
                ledgerAudit.systemBalance(SystemAccount.PAYOUT_CLEARING),
                ledgerAudit.systemBalance(SystemAccount.FEE_REVENUE), payments.countByStatus("NEEDS_REVIEW"),
                disputes.openCount(), adjustments.pendingCount(), reconciliation.openMismatches(),
                runs.isEmpty() ? null : runs.getFirst(), payments.dailyTotals(14));
    }

    @GetMapping("/transactions")
    List<PaymentOperations.TransactionRecord> transactions(@CurrentUserId Long staffId,
            @RequestParam(required = false) String q, @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) @Pattern(regexp = "PROCESSING|SUCCEEDED|FAILED|NEEDS_REVIEW") String status,
            @RequestParam(required = false) Long before) {
        staff.require(staffId);
        return payments.search(new PaymentOperations.Filter(q, type, status, null, before, PAGE));
    }

    @GetMapping("/transactions/{reference}")
    TransactionDetail transaction(@CurrentUserId Long staffId, @PathVariable String reference) {
        staff.require(staffId);
        return new TransactionDetail(
                payments.find(reference).orElseThrow(
                        () -> ApiException.notFound("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch.")),
                ledgerAudit.journalsOf(reference));
    }

    @GetMapping("/customers")
    List<UserInfo> customers(@CurrentUserId Long staffId, @RequestParam(defaultValue = "") String q) {
        staff.require(staffId);
        return users.search(q, PAGE);
    }

    @GetMapping("/customers/{id}")
    CustomerDetail customer(@CurrentUserId Long staffId, @PathVariable long id) {
        staff.require(staffId);
        UserInfo user = users.get(id);
        return new CustomerDetail(user, user.active() ? ledger.walletBalance(id) : null,
                user.active() && ledger.isWalletLocked(id), bank.linkedAccount(id).orElse(null),
                payments.search(new PaymentOperations.Filter(null, null, null, id, null, 20)));
    }

    @PostMapping("/wallets/{userId}/lock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void lockWallet(@CurrentUserId Long staffId, @PathVariable long userId, @Valid @RequestBody LockRequest request) {
        staff.require(staffId);
        UserInfo user = users.get(userId);
        transaction.executeWithoutResult(status -> {
            ledger.setWalletLocked(userId, request.locked());
            audit.record(staffId, request.locked() ? "LOCK_WALLET" : "UNLOCK_WALLET", user.phone(), request.reason());
        });
    }

    @GetMapping("/disputes")
    List<Disputes.Dispute> disputes(@CurrentUserId Long staffId) {
        staff.require(staffId);
        return disputes.latest(PAGE);
    }

    @PostMapping("/disputes/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(@CurrentUserId Long staffId, @PathVariable long id, @Valid @RequestBody AnswerRequest request) {
        staff.require(staffId, SUPPORT, ACCOUNTANT);
        disputes.answer(staffId, id, request.answer());
    }

    @GetMapping("/reconciliations")
    List<Reconciliation.Run> reconciliations(@CurrentUserId Long staffId) {
        staff.require(staffId);
        return reconciliation.latestRuns(14);
    }

    @PostMapping("/reconciliations")
    Reconciliation.Run reconcile(@CurrentUserId Long staffId, @Valid @RequestBody ReconcileRequest request) {
        staff.require(staffId, ACCOUNTANT);
        Reconciliation.Run run = reconciliation.reconcile(request.date());
        transaction.executeWithoutResult(status -> audit.record(staffId, "RECONCILE", request.date().toString(),
                "Khớp " + run.matchedCount() + "/" + run.lineCount() + " dòng, sai lệch mới: " + run.mismatchCount()));
        return run;
    }

    @GetMapping("/mismatches")
    List<Reconciliation.Mismatch> mismatches(@CurrentUserId Long staffId) {
        staff.require(staffId);
        return reconciliation.mismatches(100);
    }

    @PostMapping("/mismatches/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(@CurrentUserId Long staffId, @PathVariable long id, @Valid @RequestBody ResolveRequest request) {
        staff.require(staffId, ACCOUNTANT);
        transaction.executeWithoutResult(status -> {
            reconciliation.resolve(id, request.resolution());
            audit.record(staffId, "RESOLVE_MISMATCH", "Sai lệch " + id, request.resolution());
        });
    }

    @GetMapping("/adjustments")
    List<Adjustments.Adjustment> adjustments(@CurrentUserId Long staffId) {
        staff.require(staffId);
        return adjustments.latest(PAGE);
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    void createAdjustment(@CurrentUserId Long staffId, @Valid @RequestBody AdjustmentRequest request) {
        staff.require(staffId, SUPPORT, ACCOUNTANT);
        adjustments.create(staffId, new Adjustments.NewAdjustment(request.phone(), request.direction(),
                request.amount(), request.counterpart(), request.reason(), request.mismatchId()));
    }

    @PostMapping("/adjustments/{id}/decide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@CurrentUserId Long staffId, @PathVariable long id, @RequestBody DecideRequest request) {
        staff.require(staffId, ACCOUNTANT);
        adjustments.decide(staffId, id, request.approve());
    }

    @GetMapping("/fees")
    List<PaymentOperations.FeeRule> fees(@CurrentUserId Long staffId) {
        staff.require(staffId);
        return payments.feeRules();
    }

    @PutMapping("/fees/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeFee(@CurrentUserId Long staffId, @PathVariable TransactionType type,
            @Valid @RequestBody FeeRequest request) {
        staff.require(staffId, ADMIN);
        if (request.fixedFee().isNegative() || request.fixedFee().compareTo(Money.of(100_000)) > 0) {
            throw ApiException.unprocessable("INVALID_FEE", "Phí cố định từ 0đ đến 100.000đ.");
        }
        transaction.executeWithoutResult(status -> {
            payments.changeFee(new PaymentOperations.FeeRule(type, request.fixedFee(), request.rateBps()));
            audit.record(staffId, "CHANGE_FEE", type.name(),
                    request.fixedFee().display() + " + " + request.rateBps() / 100.0 + "%");
        });
    }

    @GetMapping("/staff")
    List<StaffService.Staff> staff(@CurrentUserId Long staffId) {
        staff.require(staffId, ADMIN);
        return staff.all();
    }

    @PostMapping("/staff")
    @ResponseStatus(HttpStatus.CREATED)
    void createStaff(@CurrentUserId Long staffId, @Valid @RequestBody StaffRequest request) {
        staff.require(staffId, ADMIN);
        staff.create(staffId, request.username(), request.fullName().strip(), request.password(), request.role());
    }

    @PostMapping("/staff/{id}/lock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void lockStaff(@CurrentUserId Long staffId, @PathVariable long id, @RequestBody LockStaffRequest request) {
        staff.require(staffId, ADMIN);
        staff.setLocked(staffId, id, request.locked());
    }

    @GetMapping("/audit-logs")
    List<AuditLog.Entry> auditLogs(@CurrentUserId Long staffId, @RequestParam(required = false) Long before) {
        staff.require(staffId, ADMIN);
        return audit.latest(before, PAGE);
    }
}
