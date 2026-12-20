# 博哥TV — 个人构建版

## 这是什么

基于 [XiaochangXu/AVBox](https://github.com/XiaochangXu/AVBox) 的个人定制构建。
原项目以 AGPL-3.0 开源，本构建遵守其条款：保留原版权声明、同许可证开源、标注修改。

## 和上游的区别

| 项 | 上游 AVBox | 本构建 |
|---|---|---|
| 应用名 | AVBox | 博哥TV / BogeTV |
| 包名 | com.github.avbox.osc | com.wespote111.wedtv |
| 版本 | 1.4.0 | 1.4.0-wespo |
| 编译方式 | 本地 | GitHub Actions 云端 |
| 签名密钥 | 本地 .key/ | 固定密钥（signing/bogetv.p12，可无缝升级） |

代码逻辑未改动。不内置任何影视源、直播源、解析接口。播放内容来自用户自行配置的第三方源，合法性由用户自行判断。

## 如何编译

1. 把本仓库推送到你自己的 GitHub 账号（必须是**你自己的仓库**，不要用别人的）。
2. 进入仓库 → Actions 标签 → 找到 "Build BogeTV" → Run workflow。
3. 约 15–30 分钟后，在本次运行页面底部 Artifacts 下载 `BogeTV-release`。
4. 解压得到 APK，传到电视/盒子安装。需 Android 7.0+，arm64-v8a 架构。

## 关于签名

- 已使用**固定签名密钥**（`signing/bogetv.p12`，base64 存于 `signing/bogetv.p12.b64`）。
- 每次编译复用同一密钥 → 新版可直接覆盖安装，配置和观看记录不丢失。
- 密钥信息：storeType=PKCS12，alias=bogetv，storepass/keypass=bogetv2026。
- **请备份 `signing/bogetv.p12.b64`**：密钥丢失后无法覆盖升级，只能先卸载旧版。

## 合法边界

- 本软件是**空壳播放器**，不含任何盗版内容。
- 用户自行配置的源，其合法性由用户承担。
- 禁止用于传播侵权、色情、违法内容。
- AGPL-3.0：分发本构建必须同时公开源码，保留上游版权声明。

## 来源

- 上游项目：https://github.com/XiaochangXu/AVBox
- 上游许可证：https://github.com/XiaochangXu/AVBox/blob/main/LICENSE
- 上游依赖：TVBoxOS (q215613905)
