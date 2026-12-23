/**
 * Bắn chuyển tiền đồng thời giữa 100 ví rồi kiểm tra không thất thoát đồng nào.
 * Bật hệ thống kèm deploy/docker-compose.loadtest.yml rồi chạy: node tools/load-test.ts [số luồng] [số giây]
 */
const PAYHUB = process.env.PAYHUB_URL ?? "http://localhost:8080";
const WALLETS = 100;
const CONCURRENCY = Number(process.argv[2] ?? 32);
const SECONDS = Number(process.argv[3] ?? 30);
const PASSWORD = "Demo@12345";
const PIN = "246810";
const AMOUNT = 1_000;

type Wallet = { phone: string; token: string };
type Overview = { walletTotal: number; bankEscrow: number; payoutClearing: number; feeRevenue: number };

async function request(path: string, token?: string, body?: object, headers: Record<string, string> = {}) {
  return fetch(`${PAYHUB}/api/v1${path}`, {
    method: body ? "POST" : "GET",
    headers: { "Content-Type": "application/json", ...(token && { Authorization: `Bearer ${token}` }), ...headers },
    body: body && JSON.stringify(body),
  });
}

async function json<T>(response: Response): Promise<T> {
  if (!response.ok) throw new Error(`${response.url}: ${response.status} ${await response.text()}`);
  return (await response.json()) as T;
}

async function login(phone: string): Promise<Wallet> {
  const { accessToken } = await json<{ accessToken: string }>(
    await request("/auth/login", undefined, { phone, password: PASSWORD }),
  );
  return { phone, token: accessToken };
}

const overview = async (token: string) => json<Overview>(await request("/admin/overview", token));

const percentile = (sorted: number[], p: number) => Math.round(sorted[Math.floor((sorted.length - 1) * p)] ?? 0);

const phones = Array.from({ length: WALLETS }, (_, i) => `0980${String(i + 1).padStart(6, "0")}`);
const wallets: Wallet[] = [];
for (let i = 0; i < WALLETS; i += 10) wallets.push(...(await Promise.all(phones.slice(i, i + 10).map(login))));
const { accessToken: staff } = await json<{ accessToken: string }>(
  await request("/admin/auth/login", undefined, { username: "admin", password: PASSWORD }),
);
const before = await overview(staff);

const latencies: number[] = [];
const errors = new Map<string, number>();
const deadline = Date.now() + SECONDS * 1_000;

async function worker() {
  while (Date.now() < deadline) {
    const from = Math.floor(Math.random() * WALLETS);
    const to = (from + 1 + Math.floor(Math.random() * (WALLETS - 1))) % WALLETS;
    const body = { receiverPhone: wallets[to].phone, amount: AMOUNT, pin: PIN };
    const start = performance.now();
    const response = await request("/transfers", wallets[from].token, body, { "Idempotency-Key": crypto.randomUUID() });
    const text = await response.text();
    if (response.ok) latencies.push(performance.now() - start);
    else {
      const reason = `${response.status} ${/"code":"(\w+)"/.exec(text)?.[1] ?? ""}`;
      errors.set(reason, (errors.get(reason) ?? 0) + 1);
    }
  }
}

const started = performance.now();
await Promise.all(Array.from({ length: CONCURRENCY }, worker));
const seconds = (performance.now() - started) / 1_000;
latencies.sort((a, b) => a - b);

const after = await overview(staff);
const gap = after.bankEscrow - after.walletTotal - after.payoutClearing - after.feeRevenue;
console.log(`${latencies.length} lần chuyển thành công trong ${seconds.toFixed(1)} giây, ${CONCURRENCY} luồng`);
console.log(`Tốc độ: ${(latencies.length / seconds).toFixed(0)} giao dịch/giây`);
console.log(`Độ trễ p50 ${percentile(latencies, 0.5)} ms, p95 ${percentile(latencies, 0.95)} ms, p99 ${percentile(latencies, 0.99)} ms`);
console.log(`Lỗi: ${errors.size === 0 ? "không có" : [...errors].map(([reason, count]) => `${reason} x${count}`).join(", ")}`);
console.log(`Tổng tiền trong ví trước ${before.walletTotal}, sau ${after.walletTotal}; tiền ở ngân hàng trừ mọi khoản phải trả: ${gap}`);
if (gap !== 0 || before.walletTotal !== after.walletTotal) {
  console.error("SAI: tiền không khớp");
  process.exitCode = 1;
}
