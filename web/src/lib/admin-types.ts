import type { LinkedAccount, Transaction, TransactionType } from "./types";

export type StaffRole = "SUPPORT" | "ACCOUNTANT" | "ADMIN";

export type Staff = { id: number; username: string; fullName: string; role: StaffRole; status: "ACTIVE" | "LOCKED" };

export type TransactionRecord = {
  id: number;
  reference: string;
  type: TransactionType;
  status: Transaction["status"];
  senderId: number | null;
  senderName: string;
  senderAccount: string;
  receiverId: number | null;
  receiverName: string;
  receiverAccount: string;
  amount: number;
  fee: number;
  note: string | null;
  failureReason: string | null;
  originalRef: string | null;
  refundedRef: string | null;
  createdAt: string;
  completedAt: string | null;
};

/** side: D là Nợ, C là Có. balanceAfter chỉ có ở tài khoản ví. */
export type Journal = {
  reference: string;
  kind: string;
  postedAt: string;
  entries: { account: string; side: "D" | "C"; amount: number; balanceAfter: number | null }[];
};

export type Customer = {
  id: number;
  phone: string;
  email: string;
  fullName: string | null;
  active: boolean;
  awaitingLink: boolean;
};

export type CustomerDetail = {
  user: Customer;
  balance: number | null;
  locked: boolean;
  bank: LinkedAccount | null;
  transactions: TransactionRecord[];
};

export type StaffDispute = {
  id: number;
  userId: number;
  transactionRef: string;
  message: string;
  status: "OPEN" | "ANSWERED";
  answer: string | null;
  createdAt: string;
  answeredAt: string | null;
  answeredBy: string | null;
};

export type ReconciliationRun = {
  id: number;
  statementDate: string;
  status: string;
  startedAt: string;
  finishedAt: string | null;
  lineCount: number | null;
  matchedCount: number | null;
  autoSettledCount: number | null;
  mismatchCount: number | null;
  unbalancedJournals: number | null;
  driftedWallets: number | null;
  bankBalance: number | null;
  walletTotal: number | null;
};

export type Mismatch = {
  id: number;
  statementDate: string;
  reference: string;
  kind: "BANK_ONLY" | "PAYHUB_ONLY" | "AMOUNT_DIFF" | "DUPLICATE_LINE";
  status: "WAITING" | "OPEN" | "RESOLVED";
  bankAmount: number | null;
  payhubAmount: number | null;
  createdAt: string;
  resolvedAt: string | null;
  resolution: string | null;
};

export type Adjustment = {
  id: number;
  customerPhone: string;
  customerName: string;
  direction: "CREDIT" | "DEBIT";
  amount: number;
  counterpart: "BANK_ESCROW" | "FEE_REVENUE";
  reason: string;
  mismatchId: number | null;
  status: "PENDING" | "APPROVED" | "REJECTED";
  createdBy: number;
  creatorName: string;
  createdAt: string;
  deciderName: string | null;
  decidedAt: string | null;
  transactionRef: string | null;
};

export type DayTotal = { day: string; count: number; amount: number };

export type Overview = {
  walletTotal: number;
  bankEscrow: number;
  payoutClearing: number;
  feeRevenue: number;
  needsReview: number;
  openDisputes: number;
  pendingAdjustments: number;
  openMismatches: number;
  lastRun: ReconciliationRun | null;
  days: DayTotal[];
};

export type AuditEntry = {
  id: number;
  staffName: string;
  action: string;
  target: string;
  detail: string | null;
  createdAt: string;
};

export const ROLE_LABEL: Record<StaffRole, string> = {
  SUPPORT: "Hỗ trợ",
  ACCOUNTANT: "Kế toán",
  ADMIN: "Quản trị",
};
