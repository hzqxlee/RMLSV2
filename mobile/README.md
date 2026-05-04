# RMSV2 移动端 · uni-app

工程师 / 老板用的 Android App(后续可加 iOS + 微信小程序)。后端同 `../backend`,走 `/api` 接口。

## 开发模式

```bash
cd mobile
npm install             # 首次
npm run dev:h5          # 浏览器开发,端口 5174
```

浏览器打开 <http://localhost:5174/>,`/api/**` 会通过 Vite 代理转到 cmuzi staging 后端。

测试账号(staging):

| 用户名 | 角色 | 密码 |
|---|---|---|
| boss | 老板(兼工程师) | 123456 |
| eng1 | 工程师 | 123456 |
| staff1 | 后勤(App 端不支持,用网页) | 123456 |

## 打 Android APK(HBuilderX 云打包路)

第一次打包比较繁琐,后续改代码重打只要点几下鼠标。

### 1. HBuilderX 导入本工程

1. 打开 HBuilderX
2. 菜单:**文件 → 导入 → 从本地目录导入** → 选 `d:\code\RMSV2\mobile\`
3. 导入后左边项目树会出现 `mobile` 节点

### 2. 注册 DCloud 账号(首次)

1. 菜单:**发行 → 原生 App 制作移动 App 安装包**
2. 弹窗顶部会提示登录 DCloud
3. 点登录 → 手机号注册 → 验证码登录。完全免费

### 3. 配置 AppID

`src/manifest.json` 里 `"appid": ""` 是空的,需要生成一个:

1. 在 HBuilderX 里双击打开 `src/manifest.json`,它会切到可视化编辑界面
2. 左侧面板选"基础配置"
3. 点**获取 AppID**(或直接填入现有 AppID)
4. DCloud 会给你分配一个 `__UNI__XXXXXXX`
5. Ctrl+S 保存

### 4. 云打包

1. 菜单:**发行 → 原生 App 制作移动 App 安装包**
2. 平台选 ✅ **Android(apk 包)**,iOS 不勾(暂不做)
3. 打包方式:
   - **使用自有证书(推荐)**:如果没有就先用"使用公共测试证书"
   - 公共测试证书只能测试用,不能上架商店,但装到自己手机上随便用
4. 点 **打包**
5. 等 5-15 分钟,右下角控制台会显示进度
6. 打包完成后会弹窗给一个下载链接,或发送到你注册 DCloud 的邮箱

### 5. 装到小米 13

方法 A — 扫二维码(推荐):
1. HBuilderX 打包成功后会显示二维码
2. 小米手机相机对着扫,选"用浏览器打开"
3. 浏览器下载 .apk 文件
4. 点"安装"(首次会跳系统设置让你授权此浏览器安装未知来源应用)

方法 B — USB 拉过去:
1. 开启小米 13 的"USB 调试"+"USB 安装"(开发者选项里)
2. 数据线连电脑
3. 把 .apk 文件拖到手机存储任意位置
4. 用文件管理器点击 .apk 安装

## 常见坑

- **首次 H5 dev 打不开**:`npm install` 要跑完,约 1000 个包 / 2 分钟
- **云打包卡住**:DCloud 服务器偶尔排队,可以换时段
- **扫码登录失败**:看 `src/api/http.js` 里 `getBaseUrl()` 的 App-Plus 分支指向的是不是 cmuzi 正确地址
- **HBuilderX 白屏**:常见是 Windows 中文路径引起,项目放英文路径(`d:\code\RMSV2\mobile\` 没问题)
- **小程序编译失败**:本 App 暂不支持小程序端,要用小程序做客户端时单独起一个 uni 工程

## 目录

```
src/
├── api/
│   └── http.js              HTTP 客户端 (uni.request + R<T> 解包 + 401 处理)
├── stores/
│   └── auth.js              Pinia auth store (token + user + roles)
├── constants/
│   └── status.js            任务/合同/采购 状态标签(与 admin-web 保持一致)
├── pages/
│   ├── login/index.vue      登录页 + 快速登录
│   ├── index/index.vue      首页 = 工程师任务看板(所有角色)
│   ├── task/detail.vue      任务详情 + 状态推进 + 工时
│   └── boss/board.vue       老板台(只有 BOSS 角色可访问)
├── App.vue                  App 入口,冷启动 token 恢复
├── main.js                  Pinia 初始化
├── manifest.json            App 元数据 / 权限 / minSdk=26
└── pages.json               页面路由 + 全局样式
```

## 后续迭代

这次搭骨架只做了 P0 功能:
- ✅ 登录 + 角色识别
- ✅ 任务列表 + 状态筛选
- ✅ 任务详情 + 基础状态推进
- ✅ 老板台汇总卡片

下一阶段需要的功能(记 TODO):
- 📷 拍照上传(对接 `/upload` 接口)
- 📝 工时填写(费用、配件用量)
- ✍️ 客户签字(canvas 签名,base64 回传)
- 🔍 扫码到场(uni.scanCode)
- 📥 采购发起(粘电商链接)
- 🔔 推送提醒(uniPush2)
