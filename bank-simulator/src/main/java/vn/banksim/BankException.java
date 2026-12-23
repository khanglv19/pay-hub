package vn.banksim;

import org.springframework.http.HttpStatus;

class BankException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    BankException(HttpStatus status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    HttpStatus status() {
        return status;
    }

    String code() {
        return code;
    }
}
