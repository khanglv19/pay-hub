package vn.payhub.bankgateway.internal;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import vn.payhub.bankgateway.BankOrder;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;

/** Gọi API ngân hàng. Mọi lỗi không rõ kết quả đều thành {@link BankUnavailableException}, không bao giờ coi là thất bại. */
@Component
class BankClient {

    record OrderResult(String reference, Money amount, String status, String reason) {
    }

    /** Ngân hàng trả lời dứt khoát là không làm. */
    static class BankRejectedException extends RuntimeException {

        private final String code;

        BankRejectedException(String code) {
            super(code);
            this.code = code;
        }

        String code() {
            return code;
        }
    }

    /** Không biết ngân hàng đã làm hay chưa. */
    static class BankUnavailableException extends RuntimeException {

        BankUnavailableException(Throwable cause) {
            super(cause);
        }
    }

    private static final ParameterizedTypeReference<Map<String, String>> TEXTS = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;

    BankClient(PayHubProperties properties) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(5));
        http = RestClient.builder()
                .requestFactory(requests)
                .baseUrl(properties.bank().url())
                .defaultHeader("X-Api-Key", properties.bank().apiKey())
                .build();
    }

    Map<String, String> banks() {
        return call(() -> http.get().uri("/api/banks").retrieve().body(TEXTS));
    }

    String requestLink(String bankCode, String accountNo, String holderName) {
        return call(() -> http.post().uri("/api/links").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("bankCode", bankCode, "accountNo", accountNo, "holderName", holderName))
                .retrieve().body(TEXTS)).get("linkId");
    }

    String confirmLink(String linkId, String otp) {
        return call(() -> http.post().uri("/api/links/{id}/confirm", linkId).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("otp", otp))
                .retrieve().body(TEXTS)).get("token");
    }

    OrderResult send(String reference, BankOrder.Kind kind, String linkToken, Money amount) {
        return call(() -> http.post().uri("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reference", reference, "kind", kind.bankKind(), "linkToken", linkToken, "amount", amount))
                .retrieve().body(OrderResult.class));
    }

    /** Rỗng nghĩa là ngân hàng chắc chắn chưa nhận lệnh này. */
    Optional<OrderResult> inquire(String reference) {
        try {
            return Optional.of(call(() -> http.get().uri("/api/orders/{reference}", reference)
                    .retrieve().body(OrderResult.class)));
        } catch (BankUnavailableException e) {
            if (e.getCause() instanceof HttpClientErrorException.NotFound) {
                return Optional.empty();
            }
            throw e;
        }
    }

    List<String> statement(LocalDate date) {
        return call(() -> http.get().uri("/api/statements/{date}", date).retrieve().body(String.class))
                .lines().skip(1).filter(line -> !line.isBlank()).toList();
    }

    Money escrowBalance() {
        return call(() -> http.get().uri("/api/escrow").retrieve()
                .body(new ParameterizedTypeReference<Map<String, Money>>() {
                })).get("balance");
    }

    private interface Call<T> {
        T run();
    }

    private static <T> T call(Call<T> call) {
        T body;
        try {
            body = call.run();
        } catch (HttpClientErrorException e) {
            // Chỉ 422 là lời từ chối; 401, 404, 429... là sự cố kỹ thuật.
            if (e.getStatusCode() == HttpStatus.UNPROCESSABLE_CONTENT) {
                Map<String, String> error = e.getResponseBodyAs(TEXTS);
                throw new BankRejectedException(error == null ? "UNKNOWN" : error.getOrDefault("code", "UNKNOWN"));
            }
            throw new BankUnavailableException(e);
        } catch (RestClientException e) {
            throw new BankUnavailableException(e);
        }
        if (body == null) {
            throw new BankUnavailableException(new IllegalStateException("Ngân hàng trả về nội dung rỗng"));
        }
        return body;
    }
}
