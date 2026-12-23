package vn.payhub.payment.internal;

/**
 * Thứ đi kèm yêu cầu để chứng minh đúng chủ ví, ngoài mã PIN.
 *
 * @param stepUpId lần xác thực tăng cường đã xong, null nếu chưa làm
 * @param deviceId mã ngẫu nhiên web gắn cho trình duyệt, null nếu không có
 */
record Proof(String stepUpId, String deviceId) {
}
