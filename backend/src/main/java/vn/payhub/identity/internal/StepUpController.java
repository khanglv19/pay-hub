package vn.payhub.identity.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/v1/step-ups")
class StepUpController {

    /** @param target người nhận: số điện thoại, mã QR, hoặc rỗng khi rút tiền */
    record StepUpRequest(
            @NotNull @Pattern(regexp = "TRANSFER|WITHDRAWAL|QR_PAYMENT", message = "Loại giao dịch không hợp lệ.") String type,
            @NotNull @Size(max = 30) String target,
            @NotNull(message = "Vui lòng nhập số tiền.") Money amount) {
    }

    record StepUpCreated(String id) {
    }

    record VerifyRequest(
            @NotNull(message = "Vui lòng nhập mã.") @Pattern(regexp = "\\d{6}", message = "Mã gồm 6 chữ số.") String otp,
            @NotNull(message = "Thiếu ảnh khuôn mặt.") StepUpService.FaceSample face) {
    }

    private final StepUpService stepUps;

    StepUpController(StepUpService stepUps) {
        this.stepUps = stepUps;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StepUpCreated request(@CurrentUserId Long userId, @Valid @RequestBody StepUpRequest request) {
        return new StepUpCreated(stepUps.request(userId, request.type(), request.target(), request.amount()));
    }

    @PostMapping("/{id}/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verify(@CurrentUserId Long userId, @PathVariable String id,
            @RequestHeader(name = "X-Device-Id", required = false) String deviceId,
            @Valid @RequestBody VerifyRequest request) {
        stepUps.verify(userId, id, request.otp(), request.face(), deviceId);
    }
}
