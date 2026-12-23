/** Hoa văn đường lưới như trên giấy bạc, vẽ bằng công thức nên không cần ảnh. */
const STEPS = 360;

function rosette(radius: number, depth: number, petals: number, phase: number): string {
  const points: string[] = [];
  for (let i = 0; i <= STEPS; i++) {
    const angle = (i / STEPS) * 2 * Math.PI;
    const r = radius + depth * Math.sin(petals * angle + phase);
    points.push(`${(200 + r * Math.cos(angle)).toFixed(1)} ${(200 + r * Math.sin(angle)).toFixed(1)}`);
  }
  return `M${points.join("L")}Z`;
}

const PATHS = [
  ...Array.from({ length: 12 }, (_, i) => rosette(140, 48, 12, (i * Math.PI) / 6)),
  ...Array.from({ length: 8 }, (_, i) => rosette(62, 26, 9, (i * Math.PI) / 4)),
];

export function Guilloche({ className = "" }: { className?: string }) {
  return (
    <svg viewBox="0 0 400 400" fill="none" stroke="currentColor" strokeWidth="0.7" aria-hidden className={className}>
      {PATHS.map((path) => (
        <path key={path} d={path} />
      ))}
    </svg>
  );
}
