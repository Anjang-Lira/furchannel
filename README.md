> **非官方声明**
>
> 本项目是个人兴趣驱动的非官方第三方客户端，与兽频道（fursuit.tv）及其运营方**没有任何隶属、合作或背书关系**。
> **本项目完全非商业**：免费、无广告、无内购、无捐赠、无任何形式的收益，纯个人学习与自用，不构成商业使用。
> 所有数据均通过开放平台授予的只读权限获取，不代理、不缓存他人隐私内容，不做端到端加密破解，也不代表官方立场。
> 若官方认为本项目不妥并要求停止，我会立即停止分发并下架。项目名称与图标均为自制，不使用官方素材。

# 兽名片 FurCard

一个用 **Jetpack Compose 原生**写的兽频道（fursuit.tv）浏览客户端早期版本。

界面全部由 Compose 绘制，只通过公开接口读取数据，不加载网页、不注入广告、不改动任何站点内容。

## 现在能做什么

| 功能 | 状态 | 是否需要登录 |
|---|---|---|
| 搜索兽兽（昵称 / 用户名 / 关键词） | 可用 | 否 |
| 数字名片详情（头像、横幅、物种、装师、地区、生日、简介、角色、返图、联系方式） | 可用 | 否 |
| 今日动态 | 可用 | **是** |
| 本地收藏 | 可用 | 否 |

## 明确不做

- 不发帖、不传图、不扩列、不点赞 —— 写操作一律不做，接口也不会去碰。
- 不读取他人私密信息，不绕过任何权限校验。
- 不做顺缘雷达 / NFC 贴贴（没有对应接口）。

## 登录是可选的

不登录就能完成"搜索 → 看名片"整条主流程。只有查看动态时才需要登录。

登录走官方网页登录页（WebView），登录成功后从本地存储中取出 access token 供后续请求使用。拿不到 token 也不会影响浏览功能——会直接降级为未登录模式。

## 构建

### 本地

```bash
# 需要 JDK 17 + Android SDK 34
export ANDROID_HOME=/path/to/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

### GitHub Actions

推送到 `main` 分支即自动构建，或手动触发 `Build APK`：

```bash
git init
git add .
git commit -m "feat: early preview"
git branch -M main
git remote add origin git@github.com:<你的账号>/<仓库名>.git
git push -u origin main
```

构建完成后在 Actions 页面的 Artifacts 里下载 `FurCard-debug-apk`。

## 技术栈

- Kotlin 2.0.20 / Jetpack Compose (BOM 2024.09.03) / Material 3
- OkHttp 4.12 + kotlinx-serialization 手动宽松解析
- Coil 2.7 图片加载
- minSdk 26 / targetSdk 34

### 两个实现上必须注意的点

1. **User-Agent 必须伪装成浏览器。** 服务端对 `okhttp/x.x` 之类的 UA 会限流甚至不响应，直接表现为"网络异常"。已在 OkHttp 拦截器里统一处理。
2. **字段类型不稳定。** 同一个 `id` 在搜索接口里是字符串、在详情接口里是数字；布尔值偶尔以字符串出现。所有解析都走 `Parser` 里的宽松取值，缺字段给默认值，不会因为单个字段变化整页崩溃。

## 免责声明

本项目是**非官方**第三方客户端，仅用于个人浏览公开数据，与 VDS / 兽频道官方无关，也未获得其授权。

fursuit.tv 站点的源文件许可声明中写明不得未经书面同意移植到其他平台。因此本项目**仅供个人学习与自用，不用于分发、不以任何形式商业化**。若原作者或权利方提出异议，应立即停止使用并删除。

数据归属 fursuit.tv 及其用户所有。

## 界面规范（硬约束）

- **界面里不允许出现 emoji**（含 🐾 ♥ ✨ 这类装饰符号）。需要图标一律用 `androidx.compose.material.icons` 的矢量图标，或直接写文字。
- 理由：跨设备字体不一致，emoji 会变成彩色方块或直接缺字，破坏 Material 3 的视觉一致性。
- CI 里有 `Guard - no emoji in UI` 这一步，源码里出现 emoji 会直接让构建失败。
