/** Mã QR chứa địa chỉ trang thanh toán, nên quét bằng camera thường của điện thoại cũng mở đúng trang. */
export const paymentUrl = (origin: string, code: string) => `${origin}/pay/${code}`;

/** Nhận cả địa chỉ đầy đủ lẫn mã gõ tay. Trả về undefined nếu không phải mã của PayHub. */
export function codeFrom(text: string): string | undefined {
  return /(?:^|\/pay\/)(QR[0-9A-Z]{6,30})$/.exec(text.trim())?.[1];
}
