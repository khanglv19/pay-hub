/** Ví nhìn từ phía khách: số dư, chuyển tiền, nạp, rút, lịch sử, hạn mức. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "identity", "ledger", "bankgateway" })
package vn.payhub.payment;
