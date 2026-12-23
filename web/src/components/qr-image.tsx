import QRCode from "qrcode";

/** Vẽ mã QR bằng SVG ngay trên máy chủ, nét ở mọi cỡ và in ra được. */
export function QrImage({ text, label, className = "" }: { text: string; label: string; className?: string }) {
  const { modules } = QRCode.create(text, { errorCorrectionLevel: "M" });
  let path = "";
  for (let y = 0; y < modules.size; y++) {
    for (let x = 0; x < modules.size; x++) {
      if (modules.get(y, x)) path += `M${x} ${y}h1v1h-1z`;
    }
  }
  return (
    <svg
      role="img"
      aria-label={label}
      viewBox={`-4 -4 ${modules.size + 8} ${modules.size + 8}`}
      shapeRendering="crispEdges"
      className={`bg-white text-ink ${className}`}
    >
      <path d={path} fill="currentColor" />
    </svg>
  );
}
