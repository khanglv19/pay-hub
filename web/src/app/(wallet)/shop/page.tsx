import type { Metadata } from "next";

import { QrImage } from "@/components/qr-image";
import { load } from "@/lib/api";
import { formatMoney } from "@/lib/format";
import { requestOrigin } from "@/lib/origin";
import { paymentUrl } from "@/lib/qr";
import type { FeeRule, Shop } from "@/lib/types";

import { NewQrForm, OpenShopForm } from "./shop-forms";

export const metadata: Metadata = { title: "Cửa hàng" };

export default async function ShopPage() {
  const [shop, fees, origin] = await Promise.all([
    load<Shop | undefined>("/merchant"),
    load<FeeRule[]>("/fees"),
    requestOrigin(),
  ]);
  const rule = fees.find((fee) => fee.type === "QR_PAYMENT");
  const fee = [rule?.rateBps && `${rule.rateBps / 100}%`, rule?.fixedFee && formatMoney(rule.fixedFee)]
    .filter(Boolean)
    .join(" + ");
  if (!shop) {
    return (
      <div className="max-w-md">
        <h1 className="text-2xl font-semibold">Mở cửa hàng</h1>
        <p className="mt-2 text-muted">
          Nhận tiền bằng mã QR vào chính ví này. {fee ? `Phí ${fee} mỗi lần khách trả, khách không mất phí.` : "Miễn phí."}
        </p>
        <OpenShopForm />
      </div>
    );
  }
  return (
    <div className="grid grid-cols-[minmax(0,1fr)] gap-8 lg:grid-cols-[minmax(0,22rem)_minmax(0,24rem)] lg:gap-12">
      <div>
        <h1 className="text-2xl font-semibold break-words">{shop.shopName}</h1>
        <p className="mt-1 text-muted tabular-nums">
          Hôm nay {shop.todayCount} lượt trả, thực nhận {formatMoney(shop.todayNet)}
        </p>
        <figure className="mt-5 rounded-2xl bg-white p-5 text-center">
          <QrImage text={paymentUrl(origin, shop.staticCode)} label={`Mã QR của ${shop.shopName}`} className="w-full" />
          <figcaption>
            <span className="block font-mono text-sm">{shop.staticCode}</span>
            <span className="mt-1 block text-sm text-muted">Mã cố định để dán ở quầy, khách tự nhập số tiền.</span>
          </figcaption>
        </figure>
      </div>
      <section>
        <h2 className="text-lg font-semibold">Tạo mã cho một đơn</h2>
        <p className="mt-1 text-muted">Mã có sẵn số tiền, dùng một lần, hết hạn sau 15 phút.</p>
        <NewQrForm fee={fee} />
      </section>
    </div>
  );
}
