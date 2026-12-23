"use client";

import { House, QrCode, ReceiptText, Send, UserRound } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";

const LINKS = [
  { href: "/", label: "Ví", icon: House },
  { href: "/transfer", label: "Chuyển tiền", icon: Send },
  { href: "/pay", label: "Quét QR", icon: QrCode },
  { href: "/history", label: "Lịch sử", icon: ReceiptText },
  { href: "/account", label: "Tài khoản", icon: UserRound },
];

export function Nav() {
  const pathname = usePathname();
  return (
    <nav
      aria-label="Chính"
      className="fixed inset-x-0 bottom-0 z-20 border-t border-line bg-white pb-[env(safe-area-inset-bottom)] lg:static lg:border-t-0 lg:border-r lg:px-4 lg:py-10"
    >
      <p className="mb-8 hidden px-3 text-2xl font-bold tracking-tight text-note-deep lg:block">PayHub</p>
      <ul className="grid grid-cols-5 lg:grid-cols-1 lg:gap-1">
        {LINKS.map(({ href, label, icon: Icon }) => {
          const active = pathname === href;
          return (
            <li key={href}>
              <Link
                href={href}
                aria-current={active ? "page" : undefined}
                className={`flex min-h-16 flex-col items-center justify-center gap-1 text-xs lg:min-h-12 lg:flex-row lg:justify-start lg:gap-3 lg:rounded-xl lg:px-3 lg:text-base ${
                  active ? "font-semibold text-note-deep lg:bg-paper" : "text-muted hover:text-ink"
                }`}
              >
                <Icon aria-hidden className="size-5.5" strokeWidth={active ? 2.4 : 1.8} />
                {label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
