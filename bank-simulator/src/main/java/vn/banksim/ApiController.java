package vn.banksim;

import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API dành cho PayHub. */
@RestController
@RequestMapping("/api")
class ApiController {

    record LinkRequest(String bankCode, String accountNo, String holderName) {
    }

    record ConfirmRequest(String otp) {
    }

    record OrderRequest(String reference, String kind, String linkToken, long amount) {
    }

    record OrderResponse(String reference, long amount, String status, String reason) {

        static OrderResponse of(Orders.Order order) {
            return new OrderResponse(order.reference(), order.amount(), order.status(), order.reason());
        }
    }

    private static final long HANG_MILLIS = 15_000;

    private final Accounts accounts;
    private final Orders orders;
    private final Statements statements;
    private final FaultInjector faults;
    private final BankProperties properties;

    ApiController(Accounts accounts, Orders orders, Statements statements, FaultInjector faults,
            BankProperties properties) {
        this.accounts = accounts;
        this.orders = orders;
        this.statements = statements;
        this.faults = faults;
        this.properties = properties;
    }

    @ModelAttribute
    void authenticate(@RequestHeader(name = "X-Api-Key", defaultValue = "") String apiKey) {
        if (!MessageDigest.isEqual(apiKey.getBytes(), properties.apiKey().getBytes())) {
            throw new BankException(HttpStatus.UNAUTHORIZED, "INVALID_API_KEY");
        }
    }

    @GetMapping("/banks")
    Map<String, String> banks() {
        return Accounts.BANKS;
    }

    @PostMapping("/links")
    Map<String, String> requestLink(@RequestBody LinkRequest request) {
        return Map.of("linkId", accounts.requestLink(request.bankCode(), request.accountNo(), request.holderName()));
    }

    @PostMapping("/links/{id}/confirm")
    Map<String, String> confirmLink(@PathVariable String id, @RequestBody ConfirmRequest request) {
        return Map.of("token", accounts.confirmLink(id, request.otp()));
    }

    @DeleteMapping("/links/{token}")
    void unlink(@PathVariable String token) {
        accounts.unlink(token);
    }

    @PostMapping("/orders")
    ResponseEntity<OrderResponse> createOrder(@RequestBody OrderRequest request) throws InterruptedException {
        if (FaultInjector.happens(faults.current().refuse())) {
            throw new BankException(HttpStatus.SERVICE_UNAVAILABLE, "BANK_BUSY");
        }
        if (request.amount() <= 0 || !("DEBIT".equals(request.kind()) || "CREDIT".equals(request.kind()))) {
            throw new BankException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_ORDER");
        }
        Orders.Order order = orders.accept(request.reference(), request.kind(), request.linkToken(), request.amount());
        if (FaultInjector.happens(faults.current().timeout())) {
            Thread.sleep(HANG_MILLIS);
        }
        return ResponseEntity.accepted().body(OrderResponse.of(order));
    }

    @GetMapping("/orders/{reference}")
    OrderResponse order(@PathVariable String reference) {
        return orders.find(reference).map(OrderResponse::of)
                .orElseThrow(() -> new BankException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND"));
    }

    @GetMapping(path = "/statements/{date}", produces = "text/csv;charset=UTF-8")
    String statement(@PathVariable LocalDate date) {
        return statements.csv(date);
    }

    @GetMapping("/escrow")
    Map<String, Long> escrow() {
        return Map.of("balance", accounts.escrowBalance());
    }

    @ExceptionHandler
    ResponseEntity<Map<String, String>> onError(BankException e) {
        return ResponseEntity.status(e.status()).body(Map.of("code", e.code()));
    }
}
