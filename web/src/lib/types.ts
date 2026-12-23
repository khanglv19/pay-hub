export type Me = {
  phone: string;
  email: string;
  fullName: string;
  status: "PENDING_KYC" | "PENDING_PIN" | "ACTIVE" | "LOCKED";
};

export type Wallet = { balance: number; monthlyUsed: number; monthlyLimit: number };

export type Transaction = {
  reference: string;
  type: "TRANSFER";
  status: "PROCESSING" | "SUCCEEDED" | "FAILED" | "NEEDS_REVIEW";
  direction: "IN" | "OUT";
  counterpartyName: string;
  counterpartyPhone: string;
  amount: number;
  fee: number;
  note: string | null;
  createdAt: string;
};

export type TransactionPage = { items: Transaction[]; next: number | null };

/** Kết quả một form: có `error` nghĩa là chưa xong. */
export type FormState = { error?: string } | undefined;
