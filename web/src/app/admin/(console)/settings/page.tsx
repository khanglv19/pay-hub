import type { Metadata } from "next";

import { ActionForm } from "@/components/admin/action-form";
import { Badge } from "@/components/admin/badge";
import { Table } from "@/components/admin/table";
import { Field, Select } from "@/components/ui";
import { changeFee, createStaff, setStaffLocked } from "@/lib/admin-actions";
import { ROLE_LABEL, type Staff } from "@/lib/admin-types";
import { staffLoad } from "@/lib/api";
import { formatNumber } from "@/lib/format";
import { TYPE_LABEL } from "@/lib/transaction";
import type { FeeRule } from "@/lib/types";

export const metadata: Metadata = { title: "Cài đặt" };

export default async function SettingsPage() {
  const [me, fees, staff] = await Promise.all([
    staffLoad<Staff>("/me"),
    staffLoad<FeeRule[]>("/fees"),
    staffLoad<Staff[]>("/staff"),
  ]);
  return (
    <>
      <h1 className="text-2xl font-semibold">Cài đặt</h1>
      <h2 className="mt-6 text-lg font-semibold">Biểu phí</h2>
      <p className="mt-1 text-muted">Áp dụng ngay cho giao dịch mới. Phí = cố định + tỷ lệ, làm tròn xuống đồng.</p>
      <div className="mt-3 grid max-w-4xl gap-4 md:grid-cols-3">
        {fees.map((fee) => (
          <ActionForm
            key={fee.type}
            action={changeFee.bind(null, fee.type)}
            buttons={[{ label: "Lưu phí", tone: "plain" }]}
            doneText="Đã lưu"
            className="space-y-3 rounded-xl bg-white p-5"
          >
            <h3 className="font-semibold">{TYPE_LABEL[fee.type]}</h3>
            <Field key={`f${fee.fixedFee}`} label="Cố định (đồng)" name="fixedFee" inputMode="numeric" required defaultValue={formatNumber(fee.fixedFee)} />
            <Field key={`r${fee.rateBps}`} label="Tỷ lệ (%)" name="percent" inputMode="decimal" required defaultValue={formatNumber(fee.rateBps / 100)} />
          </ActionForm>
        ))}
      </div>
      <h2 className="mt-8 mb-3 text-lg font-semibold">Nhân viên</h2>
      <Table
        empty=""
        columns={[{ label: "Tên đăng nhập" }, { label: "Họ và tên" }, { label: "Vai trò" }, { label: "Trạng thái" }, { label: "Xử lý" }]}
        rows={staff.map((person) => {
          const locked = person.status === "LOCKED";
          return {
            key: person.id,
            cells: [
              person.username,
              person.fullName,
              ROLE_LABEL[person.role],
              <Badge key="status" tone={locked ? "bad" : "good"}>
                {locked ? "Đã khóa" : "Đang dùng"}
              </Badge>,
              person.id === me.id ? (
                "Chính bạn"
              ) : (
                <ActionForm
                  key={person.status}
                  action={setStaffLocked.bind(null, person.id, !locked)}
                  buttons={[{ label: locked ? "Mở khóa" : "Khóa", tone: locked ? "plain" : "danger" }]}
                />
              ),
            ],
          };
        })}
      />
      <details className="mt-6 max-w-3xl rounded-xl bg-white p-5">
        <summary className="cursor-pointer font-semibold">Thêm nhân viên</summary>
        <ActionForm action={createStaff} buttons={[{ label: "Thêm nhân viên" }]} doneText="Đã thêm." className="mt-4 grid gap-4 sm:grid-cols-2">
          <Field label="Tên đăng nhập" name="username" required pattern="[a-z0-9.]{3,30}" autoComplete="off" autoCapitalize="none" />
          <Field label="Họ và tên" name="fullName" required maxLength={100} autoComplete="off" />
          <Field label="Mật khẩu ban đầu" name="password" type="password" required minLength={10} maxLength={72} autoComplete="new-password" />
          <Select label="Vai trò" name="role">
            {Object.entries(ROLE_LABEL).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </Select>
        </ActionForm>
      </details>
    </>
  );
}
