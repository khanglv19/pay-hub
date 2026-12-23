/** Nhật ký kỹ thuật: mỗi request một dòng log, và gửi log sang LogHub nếu được cấu hình. */
@org.springframework.modulith.ApplicationModule(allowedDependencies = { "shared", "payment" })
package vn.payhub.observability;
