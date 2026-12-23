/** Báo biến động số dư. Nghe sự kiện, không module nào gọi vào đây. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "identity", "payment" })
package vn.payhub.notification;
