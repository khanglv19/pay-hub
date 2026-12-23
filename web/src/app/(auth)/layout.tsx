import { Guilloche } from "@/components/guilloche";

export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-2">
      <div className="relative overflow-hidden bg-note-deep px-5 pt-8 pb-16 text-white lg:flex lg:flex-col lg:justify-end lg:p-14">
        <Guilloche className="absolute -top-24 -right-44 size-96 text-white/35 lg:-top-48 lg:-right-48 lg:size-[44rem]" />
        <p className="relative text-3xl font-bold tracking-tight lg:text-5xl">PayHub</p>
        <p className="relative mt-2 max-w-60 text-balance text-white/85 lg:max-w-sm lg:text-lg">
          Chuyển tiền bằng số điện thoại, nhận được ngay.
        </p>
      </div>
      <main className="relative -mt-6 rounded-t-3xl bg-paper px-5 py-8 lg:mt-0 lg:grid lg:items-center lg:rounded-none">
        <div className="mx-auto w-full max-w-sm">{children}</div>
      </main>
    </div>
  );
}
