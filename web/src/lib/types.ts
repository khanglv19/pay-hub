export type Me = {
  phone: string;
  email: string;
  fullName: string;
  status: "PENDING_KYC" | "PENDING_PIN" | "PENDING_LINK" | "ACTIVE" | "LOCKED";
};

export type Wallet = { balance: number; monthlyUsed: number; monthlyLimit: number };

export type TransactionType = "TRANSFER" | "TOP_UP" | "WITHDRAWAL";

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
  createdAt: string;
};

export type Bank = { code: string; name: string };

export type LinkedAccount = { id: number; bankCode: string; bankName: string; accountMasked: string };

/** rateBps: phần vạn, 100 là 1%. */
export type FeeRule = { type: TransactionType; fixedFee: number; rateBps: number };

export type TransactionPage = { items: Transaction[]; next: number | null };

/** Kết quả một form: có `error` nghĩa là chưa xong. */
export type FormState = { error?: string } | undefined;
