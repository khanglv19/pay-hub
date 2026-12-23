export type Me = {
  phone: string;
  email: string;
  fullName: string;
  status: "PENDING_KYC" | "PENDING_PIN" | "PENDING_LINK" | "ACTIVE" | "LOCKED";
};

export type Wallet = { balance: number; monthlyUsed: number; monthlyLimit: number; locked: boolean };

export type Limits = {
  monthlyUsed: number;
  monthlyLimit: number;
  movedToday: number;
  stepUpSingle: number;
  stepUpDaily: number;
  stepUpNewDevice: number;
  transferMin: number;
  bankMin: number;
  bankMax: number;
};

export type TransactionType = "TRANSFER" | "TOP_UP" | "WITHDRAWAL" | "QR_PAYMENT" | "REFUND" | "ADJUSTMENT";

export type Transaction = {
  reference: string;
  type: TransactionType;
  status: "PROCESSING" | "SUCCEEDED" | "FAILED" | "NEEDS_REVIEW";
  direction: "IN" | "OUT";
  counterpartyName: string;
  counterpartyAccount: string;
  amount: number;
  fee: number;
  note: string | null;
  failureReason: string | null;
  originalRef: string | null;
  refundedRef: string | null;
  refundable: boolean;
  createdAt: string;
};

export type Bank = { code: string; name: string };

export type LinkedAccount = { id: number; bankCode: string; bankName: string; accountMasked: string };

/** rateBps: phần vạn, 100 là 1%. */
export type FeeRule = { type: TransactionType; fixedFee: number; rateBps: number };

export type TransactionPage = { items: Transaction[]; next: number | null };

export type Shop = { shopName: string; staticCode: string; todayCount: number; todayNet: number };

/** amount null: mã cố định, người trả tự nhập số tiền. */
export type QrCode = {
  code: string;
  shopName: string;
  amount: number | null;
  description: string | null;
  status: "ACTIVE" | "PAID" | "EXPIRED";
  expiresAt: string | null;
  paidRef: string | null;
  own: boolean;
};

export type Dispute = {
  message: string;
  status: "OPEN" | "ANSWERED";
  answer: string | null;
  createdAt: string;
  answeredAt: string | null;
};

/** Giao dịch mà một lần xác thực tăng cường gắn vào. */
export type StepUpAction = { type: "TRANSFER" | "WITHDRAWAL" | "QR_PAYMENT"; target: string; amount: number };

/** undefined nghĩa là thành công. */
export type ActionFailure = { code: string; message: string } | undefined;

/** Kết quả một form: có `error` nghĩa là chưa xong. */
export type FormState = { error?: string; done?: boolean } | undefined;
