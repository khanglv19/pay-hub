package vn.payhub.identity.internal;

import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.shared.CurrentUserId;

@RestController
@RequestMapping("/api/v1")
class AccountController {

    private static final String PIN = "\\d{6}";
    private static final String PIN_MESSAGE = "Mã PIN gồm 6 chữ số.";

    record MeResponse(String phone, String email, String fullName, User.Status status) {
    }

    record KycRequest(
            @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 100, message = "Họ tên quá dài.") String fullName,
            @NotNull(message = "Vui lòng nhập ngày sinh.") @Past(message = "Ngày sinh không hợp lệ.") LocalDate dateOfBirth,
            @NotNull(message = "Vui lòng nhập số giấy tờ.")
            @Pattern(regexp = "\\d{12}", message = "Số giấy tờ gồm 12 chữ số.") String idNumber) {
    }

    record PinRequest(@NotNull(message = PIN_MESSAGE) @Pattern(regexp = PIN, message = PIN_MESSAGE) String pin) {
    }

    record ResetPinRequest(
            @NotNull(message = "Vui lòng nhập mã.") @Pattern(regexp = "\\d{6}", message = "Mã gồm 6 chữ số.") String otp,
            @NotNull(message = PIN_MESSAGE) @Pattern(regexp = PIN, message = PIN_MESSAGE) String newPin) {
    }

    private final UserService users;
    private final OnboardingService onboarding;
    private final PinService pins;

    AccountController(UserService users, OnboardingService onboarding, PinService pins) {
        this.users = users;
        this.onboarding = onboarding;
        this.pins = pins;
    }

    @GetMapping("/me")
    MeResponse me(@CurrentUserId Long userId) {
        User user = users.find(userId);
        return new MeResponse(user.phone(), user.email(), user.fullName(), user.status());
    }

    @PostMapping("/kyc")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submitKyc(@CurrentUserId Long userId, @Valid @RequestBody KycRequest request) {
        onboarding.submitKyc(userId, request.fullName(), request.dateOfBirth(), request.idNumber());
    }

    @PostMapping("/pin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void createPin(@CurrentUserId Long userId, @Valid @RequestBody PinRequest request) {
        onboarding.createPin(userId, request.pin());
    }

    @PostMapping("/pin/reset-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void requestPinReset(@CurrentUserId Long userId) {
        pins.requestReset(userId);
    }

    @PostMapping("/pin/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPin(@CurrentUserId Long userId, @Valid @RequestBody ResetPinRequest request) {
        pins.reset(userId, request.otp(), request.newPin());
    }
}
