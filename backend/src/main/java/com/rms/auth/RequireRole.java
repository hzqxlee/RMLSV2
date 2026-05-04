package com.rms.auth;

import java.lang.annotation.*;

/** 标注端点所需角色（任意匹配即可通过）。方法级优先于类级。 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {
    /** 角色常量，参见 Roles.*。空数组 = 只要求登录。 */
    String[] value() default {};
}
