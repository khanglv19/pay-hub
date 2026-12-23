package vn.payhub.bankgateway.internal;

import java.util.Comparator;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.bankgateway.LinkedAccount;
import vn.payhub.shared.CurrentUserId;

@RestController
@RequestMapping("/api/v1")
class LinkedAccountController {

    record BankView(String code, String name) {
    }

    record LinkRequest(
            @NotBlank(message = "Vui lòng chọn ngân hàng.") String bankCode,
            @NotNull(message = "Vui lòng nhập số tài khoản.")
            @Pattern(regexp = "\\d{6,19}", message = "Số tài khoản chỉ gồm 6 đến 19 chữ số.") String accountNo) {
    }

    record ConfirmRequest(
            @NotNull(message = "Vui lòng nhập mã.") @Pattern(regexp = "\\d{6}", message = "Mã gồm 6 chữ số.") String otp) {
    }

    private final LinkedAccounts linkedAccounts;

    LinkedAccountController(LinkedAccounts linkedAccounts) {
        this.linkedAccounts = linkedAccounts;
    }

    @GetMapping("/banks")
    List<BankView> banks() {
        return linkedAccounts.banks().entrySet().stream()
                .map(bank -> new BankView(bank.getKey(), bank.getValue()))
                .sorted(Comparator.comparing(BankView::name))
                .toList();
    }

    /** 204 nếu chưa liên kết. */
    @GetMapping("/linked-account")
    ResponseEntity<LinkedAccount> current(@CurrentUserId Long userId) {
        return linkedAccounts.find(userId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/linked-accounts")
    @ResponseStatus(HttpStatus.ACCEPTED)
    LinkedAccounts.LinkRequested request(@CurrentUserId Long userId, @Valid @RequestBody LinkRequest request) {
        return linkedAccounts.request(userId, request.bankCode(), request.accountNo());
    }

    @PostMapping("/linked-accounts/{requestId}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@CurrentUserId Long userId, @PathVariable String requestId, @Valid @RequestBody ConfirmRequest request) {
        linkedAccounts.confirm(userId, requestId, request.otp());
    }
}
