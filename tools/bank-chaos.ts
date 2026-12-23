/**
 * Bật lỗi ngẫu nhiên ở ngân hàng giả lập, nạp và rút hàng loạt, rồi kiểm tra từng giao dịch và từng số dư.
 * Chạy khi cả hệ thống đang bật với dữ liệu demo: node --env-file=deploy/.env tools/bank-chaos.ts
 */
const PAYHUB = process.env.PAYHUB_URL ?? "http://localhost:8080";
const BANK = process.env.BANK_URL ?? "http://localhost:8090";
const ORDERS_PER_USER = 10;
const AMOUNT = 10_000;
const DEADLINE_MS = 4 * 60_000;

type Transaction = { reference: string; type: string; status: string; amount: number; fee: number };

const TROUBLE = { refuse: 30, timeout: 20, lostWebhook: 30, duplicateWebhook: 40, lateWebhook: 10, delayMillis: 1000 };
const CALM = { refuse: 0, timeout: 0, lostWebhook: 0, duplicateWebhook: 0, lateWebhook: 0, delayMillis: 1500 };

async function setFaults(faults: Record<string, number>) {
  const body = new URLSearchParams(Object.entries(faults).map(([name, value]) => [name, String(value)]));
  await fetch(`${BANK}/faults`, { method: "POST", body });
}

async function call<T>(token: string, path: string, body?: object): Promise<T> {
  const response = await fetch(`${PAYHUB}/api/v1${path}`, {
    method: body ? "POST" : "GET",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      "Idempotency-Key": crypto.randomUUID(),
    },
    body: body && JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${path}: ${response.status} ${await response.text()}`);
  return (await response.json()) as T;
}

async function login(phone: string): Promise<string> {
  const response = await fetch(`${PAYHUB}/api/v1/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ phone, password: "Demo@12345" }),
  });
  if (!response.ok) throw new Error(`Không đăng nhập được ví ${phone}: ${response.status}`);
  return ((await response.json()) as { accessToken: string }).accessToken;
}

const balanceOf = async (token: string) => (await call<{ balance: number }>(token, "/wallet")).balance;

async function bankStatus(reference: string): Promise<string> {
  const response = await fetch(`${BANK}/api/orders/${reference}`, {
    headers: { "X-Api-Key": process.env.PAYHUB_BANK_API_KEY ?? "" },
  });
  return response.ok ? ((await response.json()) as { status: string }).status : `HTTP ${response.status}`;
}

async function runWallet(phone: string): Promise<string[]> {
  const token = await login(phone);
  const before = await balanceOf(token);
  const orders: Transaction[] = [];
  for (let i = 0; i < ORDERS_PER_USER; i++) {
    const path = i % 2 === 0 ? "/topups" : "/withdrawals";
    orders.push(await call<Transaction>(token, path, { amount: AMOUNT, pin: "246810" }));
  }

  const problems: string[] = [];
  const deadline = Date.now() + DEADLINE_MS;
  let expected = before;
  for (const { reference } of orders) {
    let order = await call<Transaction>(token, `/transactions/${reference}`);
    while (order.status === "PROCESSING" && Date.now() < deadline) {
      await new Promise((resolve) => setTimeout(resolve, 1000));
      order = await call<Transaction>(token, `/transactions/${reference}`);
    }
    const atBank = await bankStatus(reference);
    if (order.status !== atBank) problems.push(`${reference}: PayHub ${order.status}, ngân hàng ${atBank}`);
    if (order.status === "SUCCEEDED") {
      expected += order.type === "TOP_UP" ? order.amount : -(order.amount + order.fee);
    }
  }
  const after = await balanceOf(token);
  if (after !== expected) problems.push(`Ví ${phone}: số dư ${after}, đúng ra phải là ${expected}`);
  return problems;
}

const started = Date.now();
await setFaults(TROUBLE);
try {
  const problems = (await Promise.all(["0901000001", "0901000002", "0901000003"].map(runWallet))).flat();
  console.log(`${3 * ORDERS_PER_USER} lệnh, ${Math.round((Date.now() - started) / 1000)} giây`);
  if (problems.length > 0) {
    console.error(problems.join("\n"));
    process.exitCode = 1;
  } else {
    console.log("Mọi giao dịch khớp với ngân hàng, mọi số dư đúng.");
  }
} finally {
  await setFaults(CALM);
}
export {};
