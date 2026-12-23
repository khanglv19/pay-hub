package vn.payhub.identity;

public record UserInfo(long id, String phone, String email, String fullName, boolean active) {
}
