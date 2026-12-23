"use client";

import { ArrowLeftRight, ClipboardList, Gauge, MessageCircleQuestion, Scale, Settings, SquarePen, Users } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";

import type { StaffRole } from "@/lib/admin-types";

const LINKS = [
  { href: "/admin", label: "Tổng quan", icon: Gauge },
  { href: "/admin/transactions", label: "Giao dịch", icon: ArrowLeftRight },
  { href: "/admin/customers", label: "Khách hàng", icon: Users },
  { href: "/admin/disputes", label: "Khiếu nại", icon: MessageCircleQuestion },
  { href: "/admin/adjustments", label: "Điều chỉnh", icon: SquarePen },
  { href: "/admin/reconciliation", label: "Đối soát", icon: Scale },
  { href: "/admin/audit", label: "Nhật ký", icon: ClipboardList, adminOnly: true },
  { href: "/admin/settings", label: "Cài đặt", icon: Settings, adminOnly: true },
];

export function AdminNav({ role }: { role: StaffRole }) {
  const pathname = usePathname();
  return (
    <nav aria-label="Khu vận hành" className="overflow-x-auto">
      <ul className="flex gap-1 lg:flex-col">
        {LINKS.filter((link) => !link.adminOnly || role === "ADMIN").map(({ href, label, icon: Icon }) => {
          const active = href === "/admin" ? pathname === href : pathname.startsWith(href);
          return (
            <li key={href}>
              <Link
                href={href}
                aria-current={active ? "page" : undefined}
                className={`flex min-h-11 items-center gap-3 rounded-lg px-3 whitespace-nowrap ${
                  active ? "bg-white/15 font-semibold" : "text-white/85 hover:bg-white/10"
                }`}
              >
                <Icon aria-hidden className="size-5" />
                {label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
