package vn.payhub.backoffice.internal;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.payhub.shared.CurrentUserId;

/** Phía khách. */
@RestController
@RequestMapping("/api/v1/disputes")
class DisputeController {

    record OpenRequest(
            @NotBlank(message = "Thiếu mã giao dịch.") String reference,
            @NotBlank(message = "Vui lòng mô tả sự cố.") @Size(max = 1000, message = "Mô tả dài tối đa 1.000 ký tự.")
            String message) {
    }

    record CustomerView(String message, String status, String answer, Instant createdAt, Instant answeredAt) {
    }

    private final Disputes disputes;

    DisputeController(Disputes disputes) {
        this.disputes = disputes;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void open(@CurrentUserId Long userId, @Valid @RequestBody OpenRequest request) {
        disputes.open(userId, request.reference(), request.message());
    }

    @GetMapping
    List<CustomerView> of(@CurrentUserId Long userId, @RequestParam String reference) {
        return disputes.of(userId, reference).stream()
                .map(found -> new CustomerView(found.message(), found.status(), found.answer(), found.createdAt(),
                        found.answeredAt()))
                .toList();
    }
}
