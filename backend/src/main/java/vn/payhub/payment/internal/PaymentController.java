package vn.payhub.payment.internal;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.payment.PaymentOperations;
import vn.payhub.shared.CurrentUserId;
import vn.payhub.shared.Money;

@RestController
@RequestMapping("/api/v1")
class PaymentController {

    record TransferRequest(
            @NotBlank(message = "Vui lòng nhập số điện thoại người nhận.") String receiverPhone,
            @NotNull(message = "Vui lòng nhập số tiền.") Money amount,
            @Size(max = 200, message = "Lời nhắn dài tối đa 200 ký tự.") String note,
            @NotNull(message = "Mã PIN gồm 6 chữ số.")
            @Pattern(regexp = "\\d{6}", message = "Mã PIN gồm 6 chữ số.") String pin) {
    }

    record BankTransferRequest(
            @NotNull(message = "Vui lòng nhập số tiền.") Money amount,
            @NotNull(message = "Mã PIN gồm 6 chữ số.")
            @Pattern(regexp = "\\d{6}", message = "Mã PIN gồm 6 chữ số.") String pin) {
    }

    static final String KEY = "[A-Za-z0-9-]{8,100}";
    static final String KEY_MESSAGE = "Idempotency-Key không hợp lệ.";

    private final TransferService transfers;
    private final BankTransferService bankTransfers;
    private final FeeRules fees;
    private final PaymentQueries queries;

    PaymentController(TransferService transfers, BankTransferService bankTransfers, FeeRules fees,
            PaymentQueries queries) {
        this.transfers = transfers;
        this.bankTransfers = bankTransfers;
        this.fees = fees;
        this.queries = queries;
    }

    @GetMapping("/wallet")
    PaymentQueries.WalletView wallet(@CurrentUserId Long userId) {
        return queries.wallet(userId);
    }

    @GetMapping("/recipients")
    PaymentQueries.RecipientView recipient(@CurrentUserId Long userId, @RequestParam String phone) {
        return queries.recipient(userId, phone);
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    TransactionView transfer(@CurrentUserId Long userId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY, message = KEY_MESSAGE) String idempotencyKey,
            @RequestHeader(name = "X-Step-Up", required = false) String stepUpId,
            @RequestHeader(name = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody TransferRequest request) {
        return transfers.transfer(new TransferService.Command(userId, request.receiverPhone(), request.amount(),
                request.note(), request.pin(), idempotencyKey, new Proof(stepUpId, deviceId)));
    }

    /** 202: tiền chưa vào ví, chờ ngân hàng. */
    @PostMapping("/topups")
    @ResponseStatus(HttpStatus.ACCEPTED)
    TransactionView topUp(@CurrentUserId Long userId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY, message = KEY_MESSAGE) String idempotencyKey,
            @Valid @RequestBody BankTransferRequest request) {
        return bankTransfers.topUp(
                new BankTransferService.Command(userId, request.amount(), request.pin(), idempotencyKey,
                        new Proof(null, null)));
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.ACCEPTED)
    TransactionView withdraw(@CurrentUserId Long userId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY, message = KEY_MESSAGE) String idempotencyKey,
            @RequestHeader(name = "X-Step-Up", required = false) String stepUpId,
            @RequestHeader(name = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody BankTransferRequest request) {
        return bankTransfers.withdraw(
                new BankTransferService.Command(userId, request.amount(), request.pin(), idempotencyKey,
                        new Proof(stepUpId, deviceId)));
    }

    @GetMapping("/limits")
    PaymentQueries.LimitsView limits(@CurrentUserId Long userId) {
        return queries.limits(userId);
    }

    @GetMapping("/fees")
    List<PaymentOperations.FeeRule> fees() {
        return fees.all();
    }

    @GetMapping("/transactions")
    PaymentQueries.TransactionPage history(@CurrentUserId Long userId, @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.history(userId, before, size);
    }

    @GetMapping("/transactions/{reference}")
    TransactionView transaction(@CurrentUserId Long userId, @PathVariable String reference) {
        return queries.transaction(userId, reference);
    }
}
