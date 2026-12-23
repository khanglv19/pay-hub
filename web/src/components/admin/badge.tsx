const TONE = {
  good: "bg-in/10 text-in",
  bad: "bg-danger/10 text-danger",
  waiting: "bg-lotus/10 text-lotus",
  quiet: "bg-paper text-muted",
};

export function Badge({ tone, children }: { tone: keyof typeof TONE; children: React.ReactNode }) {
  return <span className={`inline-block rounded-md px-2 py-0.5 text-xs font-semibold whitespace-nowrap ${TONE[tone]}`}>{children}</span>;
}
