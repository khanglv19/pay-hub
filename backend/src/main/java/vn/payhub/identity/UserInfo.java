package vn.payhub.identity;

/** @param awaitingLink đã xong eKYC và PIN, chỉ còn chờ liên kết ngân hàng */
public record UserInfo(long id, String phone, String email, String fullName, boolean active, boolean awaitingLink) {
}
