package com.tmc.attendance.audit.rbac;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Đánh dấu handler cần quyền. {@link RbacInterceptor} kiểm token, kiểm quyền và ghi audit.
 * Handler không có annotation này là API công khai (ví dụ quét QR tại kiosk).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    Permission value();
}
