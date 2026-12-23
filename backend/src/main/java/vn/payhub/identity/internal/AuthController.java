package vn.payhub.identity.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    // BCrypt chỉ dùng 72 byte đầu của mật khẩu.
    private static final String PASSWORD = "(?=.*[A-Za-z])(?=.*\\d)[\\x20-\\x7E]{8,72}";
    private static final String PASSWORD_MESSAGE = "Mật khẩu cần từ 8 đến 72 ký tự không dấu, có cả chữ và số.";

    record RegisterRequest(
            @NotBlank(message = "Vui lòng nhập số điện thoại.") String phone,
            @NotBlank(message = "Vui lòng nhập email.") @Email(message = "Email không hợp lệ.")
            @Size(max = 200, message = "Email quá dài.") String email,
            @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 100, message = "Họ tên quá dài.") String fullName,
            @NotNull(message = "Vui lòng nhập mật khẩu.")
            @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String password) {
    }

    record VerifyEmailRequest(
            @NotBlank(message = "Vui lòng nhập số điện thoại.") String phone,
            @NotNull(message = "Vui lòng nhập mã.") @Pattern(regexp = "\\d{6}", message = "Mã gồm 6 chữ số.") String code) {
    }

    record PhoneRequest(@NotBlank(message = "Vui lòng nhập số điện thoại.") String phone) {
    }

    record LoginRequest(
            @NotBlank(message = "Vui lòng nhập số điện thoại.") String phone,
            @NotBlank(message = "Vui lòng nhập mật khẩu.") @Size(max = 72, message = "Mật khẩu quá dài.") String password) {
    }

    record ResetPasswordRequest(
            @NotBlank(message = "Vui lòng nhập số điện thoại.") String phone,
            @NotNull(message = "Vui lòng nhập mã.") @Pattern(regexp = "\\d{6}", message = "Mã gồm 6 chữ số.") String code,
            @NotNull(message = "Vui lòng nhập mật khẩu.")
            @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String newPassword) {
    }

    record RefreshRequest(@NotBlank(message = "Thiếu refresh token.") String refreshToken) {
    }

    private final AuthService auth;
    private final TokenService tokens;

    AuthController(AuthService auth, TokenService tokens) {
        this.auth = auth;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void register(@Valid @RequestBody RegisterRequest request) {
        auth.register(request.phone(), request.email(), request.fullName(), request.password());
    }

    @PostMapping("/verify-email")
    TokenService.Tokens verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        return auth.verifyEmail(request.phone(), request.code());
    }

    @PostMapping("/resend-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resendOtp(@Valid @RequestBody PhoneRequest request) {
        auth.resendOtp(request.phone());
    }

    @PostMapping("/login")
    TokenService.Tokens login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request.phone(), request.password());
    }

    @PostMapping("/password/reset-otp")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void requestPasswordReset(@Valid @RequestBody PhoneRequest request) {
        auth.requestPasswordReset(request.phone());
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request.phone(), request.code(), request.newPassword());
    }

    @PostMapping("/refresh")
    TokenService.Tokens refresh(@Valid @RequestBody RefreshRequest request) {
        return tokens.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        tokens.endSession(request.refreshToken());
    }
}
