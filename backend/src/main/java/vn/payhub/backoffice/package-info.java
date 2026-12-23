/** Khu vực vận hành: nhân viên, tra cứu, khiếu nại, điều chỉnh hai người duyệt, nhật ký thao tác. */
@org.springframework.modulith.ApplicationModule(
        allowedDependencies = { "shared", "identity", "ledger", "payment", "bankgateway", "reconciliation" })
package vn.payhub.backoffice;
