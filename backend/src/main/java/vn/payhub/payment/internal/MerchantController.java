package vn.payhub.payment.internal;

import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.shared.CurrentUserId;
import vn.payhub.shared.Money;

@RestController
@RequestMapping("/api/v1")
class MerchantController {

    record OpenShopRequest(
            @NotBlank(message = "Vui lòng nhập tên cửa hàng.") @Size(max = 60, message = "Tên cửa hàng dài tối đa 60 ký tự.")
            String shopName) {
    }

    record CreateCodeRequest(
            @NotNull(message = "Vui lòng nhập số tiền.") Money amount,
            @Size(max = 100, message = "Nội dung dài tối đa 100 ký tự.") String description) {
    }

    record PayRequest(
            @NotBlank(message = "Thiếu mã QR.") String code,
            @NotNull(message = "Vui lòng nhập số tiền.") Money amount,
            @NotNull(message = "Mã PIN gồm 6 chữ số.")
            @Pattern(regexp = "\\d{6}", message = "Mã PIN gồm 6 chữ số.") String pin) {
    }

    record RefundRequest(
            @NotBlank(message = "Thiếu mã giao dịch.") String reference,
            @NotNull(message = "Mã PIN gồm 6 chữ số.")
            @Pattern(regexp = "\\d{6}", message = "Mã PIN gồm 6 chữ số.") String pin) {
    }

    /** @param paidRef chỉ chủ cửa hàng thấy */
    record QrCodeView(String code, String shopName, Money amount, String description, MerchantService.QrStatus status,
            Instant expiresAt, String paidRef, boolean own) {

        static QrCodeView of(MerchantService.QrCode qr, long viewerId) {
            boolean own = qr.merchantId() == viewerId;
            return new QrCodeView(qr.code(), qr.shopName(), qr.amount(), qr.description(), qr.status(), qr.expiresAt(),
                    own ? qr.paidRef() : null, own);
        }
    }

    private final MerchantService merchants;

    MerchantController(MerchantService merchants) {
        this.merchants = merchants;
    }

    /** 204 nếu chưa mở cửa hàng. */
    @GetMapping("/merchant")
    ResponseEntity<MerchantService.Shop> shop(@CurrentUserId Long userId) {
        return merchants.shop(userId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/merchant")
    @ResponseStatus(HttpStatus.CREATED)
    MerchantService.Shop open(@CurrentUserId Long userId, @Valid @RequestBody OpenShopRequest request) {
        return merchants.open(userId, request.shopName());
    }

    @PostMapping("/merchant/qr-codes")
    @ResponseStatus(HttpStatus.CREATED)
    QrCodeView createCode(@CurrentUserId Long userId, @Valid @RequestBody CreateCodeRequest request) {
        return QrCodeView.of(merchants.createCode(userId, request.amount(), request.description()), userId);
    }

    @GetMapping("/qr-codes/{code}")
    QrCodeView code(@CurrentUserId Long userId, @PathVariable String code) {
        return QrCodeView.of(merchants.code(code), userId);
    }

    @PostMapping("/qr-payments")
    @ResponseStatus(HttpStatus.CREATED)
    TransactionView pay(@CurrentUserId Long userId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = PaymentController.KEY, message = PaymentController.KEY_MESSAGE)
            String idempotencyKey,
            @RequestHeader(name = "X-Step-Up", required = false) String stepUpId,
            @RequestHeader(name = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody PayRequest request) {
        return merchants.pay(new MerchantService.PayCommand(userId, request.code(), request.amount(), request.pin(),
                idempotencyKey, new Proof(stepUpId, deviceId)));
    }

    @PostMapping("/merchant/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    TransactionView refund(@CurrentUserId Long userId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = PaymentController.KEY, message = PaymentController.KEY_MESSAGE)
            String idempotencyKey,
            @Valid @RequestBody RefundRequest request) {
        return merchants.refund(
                new MerchantService.RefundCommand(userId, request.reference(), request.pin(), idempotencyKey));
    }
}
