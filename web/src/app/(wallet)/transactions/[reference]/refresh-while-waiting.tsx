"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";

const DELAYS = [1_500, 1_500, 2_000, 3_000, 5_000, 10_000];

/** Vẽ lại trang cho tới khi có kết quả, thưa dần rồi giữ nhịp 10 giây. */
export function RefreshWhileWaiting() {
  const router = useRouter();
  useEffect(() => {
    let attempt = 0;
    let timer: ReturnType<typeof setTimeout>;
    const schedule = () => {
      timer = setTimeout(() => {
        router.refresh();
        attempt++;
        schedule();
      }, DELAYS[Math.min(attempt, DELAYS.length - 1)]);
    };
    schedule();
    return () => clearTimeout(timer);
  }, [router]);
  return null;
}
