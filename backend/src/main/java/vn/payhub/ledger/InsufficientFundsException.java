package vn.payhub.ledger;

import org.springframework.http.HttpStatus;

import vn.payhub.shared.ApiException;

public class InsufficientFundsException extends ApiException {

    public InsufficientFundsException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "INSUFFICIENT_FUNDS", "Số dư ví không đủ.");
    }
}
