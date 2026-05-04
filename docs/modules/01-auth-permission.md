# 01 · 认证与权限

## 1. 概述

**目标**：实现三角色 RBAC 权限模型，覆盖 Web 端、移动端、小程序端统一认证。

**角色**：BOSS（老板）/ STAFF（后勤）/ ENGINEER（工程师，含外协）/ CUSTOMER（客户，小程序独立身份）。

**强约束**：

- 全私有化部署，不使用第三方登录（微信登录仅限客户小程序）
- 所有操作必须可审计
- 数据隔离必须在服务端强制，不能依赖前端过滤

## 2. 数据模型

### 2.1 `sys_user` 系统用户

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| id | PK BI | 是 | |
| username | S(50) UK | 是 | 登录名，全小写，3-20 字符 |
| password_hash | S(255) | 是 | BCrypt cost 10 |
| real_name | S(50) | 是 | |
| phone | S(20) | 是 | 中国手机号 11 位 |
| email | S(100) | 否 | |
| dept_id | BI FK | 否 | `org_department.id` |
| avatar_url | S(500) | 否 | |
| status | TI | 是 | 1=启用 0=停用，默认 1 |
| last_login_at | DT | 否 | |
| last_login_ip | S(50) | 否 | |
| password_reset_required | TI | 否 | 1=下次登录必须改密码 |
| created_at | DT | 是 | 默认 NOW |
| updated_at | DT | 是 | ON UPDATE |

**唯一约束**：`username` 全局唯一；`phone` 全局唯一（便于手机号找回）。

### 2.2 `sys_role` 角色

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| code | S(50) UK | 枚举：`BOSS` `STAFF` `ENGINEER` `CUSTOMER` |
| name | S(50) | 显示名 |
| description | T | |

**种子数据**：四个固定角色初始化后不可删除。

### 2.3 `sys_user_role` 用户-角色关联

| user_id | role_id | PK(user_id, role_id) |
| --- | --- | --- |

**约束**：一个用户至少一个角色；同一用户可兼多角色（罕见，但预留）。

### 2.4 `org_department` 组织架构

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| parent_id | BI | 自关联，根节点为 NULL |
| name | S(100) | 部门名 |
| region | S(50) | 区域编码（预留全国布点）|
| sort | I | 排序 |
| created_at | DT | |

### 2.5 `sys_permission` 功能权限点（细粒度，可选）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| code | S(100) UK | 如 `contract:cost:view` |
| name | S(100) | 显示名 |
| module | S(50) | 模块分组 |

### 2.6 `sys_role_permission` 角色-权限

| role_id | permission_id | PK |
| --- | --- | --- |

一期默认按角色硬编码权限矩阵，表预留用于二期开放自定义。

### 2.7 `customer_user` 客户侧用户（小程序）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | PK BI | |
| customer_id | BI FK | 所属客户 |
| contact_id | BI FK | 绑定的联系人 |
| wx_openid | S(100) UK | 微信 openid |
| wx_unionid | S(100) | 微信 unionid |
| nickname | S(100) | |
| avatar_url | S(500) | |
| phone | S(20) | |
| bound_at | DT | |
| last_active_at | DT | |
| status | TI | 1=有效 0=解绑 |

**绑定规则**：客户扫码首次打开小程序 → 静默 wx.login 拿 openid → 若已绑定直接进首页；否则弹出"绑定手机号"向后端查询是否有匹配的 `customer_contact.phone`，匹配成功即绑定，否则进入"联系我司客服协助绑定"流程。

## 3. 业务规则

### 3.1 密码策略

- 最少 8 位，必须含数字+字母
- 新用户初始密码 = `手机号后6位`，`password_reset_required=1` 强制首次登录改密
- 连续 5 次登录失败锁定账号 30 分钟，审计日志记录
- 密码 180 天强制重置（可在系统参数里调）

### 3.2 Token 策略

- JWT 签名算法 HS256
- AccessToken 有效期 2 小时
- RefreshToken 有效期 7 天
- 同一账号多端登录允许，但强制踢掉超过 5 个 session 的最早一个
- 登出时 AccessToken 加入 Redis 黑名单至过期

### 3.3 数据隔离

| 角色 | 客户数据 | 合同数据 | 任务数据 | 财务数据 |
| --- | --- | --- | --- | --- |
| BOSS | 全 | 全 | 全 | 全 |
| STAFF | 全 | 全 | 全 | 全（开票、回款） |
| ENGINEER | 被派关联 | 关联合同可见（不看金额） | 自己主修+协作 | 否 |
| ENGINEER（外协） | 同上 | 同上但合同原文禁 | 同上 | 否；报价金额禁 |
| CUSTOMER | 仅自己 customer_id | 仅自己 | 仅自己 | 自己账单 |

服务端在每个查询拼接 WHERE 条件，由中间件从 JWT 解析角色并强制注入。

### 3.4 权限矩阵

详见主文档第 3.2 节。实现方式：

- 一期：角色硬编码 + 接口注解 `@RequireRole({BOSS, STAFF})` / `@RequireSelf`
- 接口层：Spring Security 拦截 401/403
- 前端：菜单、按钮按角色显隐，但仅作为 UX，不作为安全边界

## 4. API 契约

### 4.1 登录

`POST /api/auth/login`

请求：

```json
{ "username": "zhangsan", "password": "xxx", "captcha": "abcd", "captchaToken": "..." }
```

响应：

```json
{
  "code": 0,
  "data": {
    "accessToken": "eyJ...",
    "refreshToken": "eyJ...",
    "user": { "id": 1, "username": "zhangsan", "realName": "张三", "roles": ["ENGINEER"], "avatarUrl": "..." },
    "passwordResetRequired": false
  }
}
```

错误码：`1001` 用户名或密码错误 / `1002` 账号锁定 / `1003` 验证码错误 / `1004` 账号停用。

连续失败 3 次开始要求图形验证码。

### 4.2 刷新 Token

`POST /api/auth/refresh`
Body `{ refreshToken }` → 返回新 accessToken。

### 4.3 登出

`POST /api/auth/logout` → AccessToken 入黑名单。

### 4.4 当前用户

`GET /api/auth/me` → 返回用户信息、角色、可见权限码列表。

### 4.5 改密

`POST /api/auth/change-password`
Body `{ oldPassword, newPassword }`

### 4.6 小程序登录

`POST /api/auth/miniapp/login`
Body `{ code, instrumentQr }` （code 为 wx.login 拿到的；instrumentQr 可选：扫码入口时携带）
返回同 4.1，但 user 结构是 `customer_user`。

### 4.7 小程序绑定手机号

`POST /api/auth/miniapp/bind-phone`
Body `{ encryptedData, iv }` → 解密微信手机号 → 匹配 customer_contact.phone → 绑定。

### 4.8 用户管理（BOSS only）

- `GET /api/users?page=1&size=20&keyword=&roleCode=`
- `POST /api/users`（创建，返回初始密码）
- `PUT /api/users/{id}`
- `POST /api/users/{id}/reset-password`
- `POST /api/users/{id}/disable` / `/enable`

## 5. 边界与异常

1. 用户名与手机号同时允许登录（先查 username，未命中再查 phone）
2. 禁用账号的 Token 在下次鉴权时立即失效（每次鉴权查 status）
3. 修改角色后，该用户所有 session 强制刷新（Redis 记录 `user:{id}:role_version`，Token 带 version）
4. BOSS 账号只能由 BOSS 本人或系统初始化脚本创建；不能删除最后一个 BOSS

## 6. AI 集成点

本模块无直接 AI 调用，但提供 `/api/auth/me` 给所有 Agent 获取当前用户身份用于：

- ai_log 记录 user_id
- 权限过滤（NL2SQL Agent 只生成当前用户有权访问的表的 SQL）

## 7. 测试要点

- 登录失败次数锁定、自动解锁
- Token 过期/篡改/黑名单
- 数据隔离测试：ENGINEER 直接调 `/api/tasks/{id}` 访问别人任务应 403
- 外协权限裁剪：/api/contracts/{id}` 不返回 amount 字段
- 小程序绑定：手机号匹配失败、重复绑定
- 首登强制改密

## 8. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-04-17 | v1.0 | 初版 |
