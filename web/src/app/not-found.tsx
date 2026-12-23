import Link from "next/link";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center gap-4 px-5">
      <h1 className="text-2xl font-semibold">Không có trang này</h1>
      <Link href="/" className="font-medium text-note underline underline-offset-4">
        Về trang chính
      </Link>
    </main>
  );
}
