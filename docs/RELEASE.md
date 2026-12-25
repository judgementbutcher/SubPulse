# SubPulse 发布与验证

源码版本与实际发布记录分别维护。下载以 [GitHub Releases](https://github.com/judgementbutcher/SubPulse/releases) 为准。[发布工作流](../.github/workflows/release.yml) 仅在推送正式标签时签名和发布。手动运行会构建未签名的验证产物，不登录镜像仓库。

| 触发方式                                  | 版本检查                                      | 发布内容                                        |
| ----------------------------------------- | --------------------------------------------- | ----------------------------------------------- |
| `vX.Y.Z`，上个通用标签以来有 Web 相关改动 | npm、锁文件、Android `versionName` 与标签一致 | 签名 APK、Web 升级包及签名清单、GHCR 双架构镜像 |
| `vX.Y.Z`，仅 Android 或文档有改动         | Android 与标签一致，npm 与锁文件内部一致      | 仅签名 APK                                      |
| `android-vX.Y.Z`                          | 与上一行相同                                  | 仅签名 APK，不消耗待发的 Web 变更               |
| 手动运行                                  | 只检查 npm 与锁文件                           | 工作流内的验证产物                              |

通用标签从当前提交的父提交开始寻找最近的 `v[0-9]*` 祖先。Web 范围含 `app`、`shared`、`worker`、`docker`、`scripts`、npm 元数据、Wrangler 配置和发布工作流。无祖先时按双端构建。仅改文档通常无需打标签。

## 维护者检查单

1. 在 [Android 构建配置](../android/app/build.gradle.kts) 更新 `versionName`，并将 `versionCode` 提高到超过上一个发布版的值。双端版本同时更新根目录 npm 元数据。仅移动端发版保留原 Web 版本，否则 Web 可能提示不存在的更新。
2. 按 [README](../README.md) 执行代码、格式、语言、测试和构建检查。可用 `node scripts/release-version.mjs v1.3.3 true` 在本地模拟双端版本核对。第二个参数表示是否包含 Web。
3. 核对同一提交的 Web 测试、Android 单测、R8 和 API 29/35 模拟器结果。标签工作流不会自动等待分支 CI。设备交互测试会修改锁屏设置，只在专用模拟器上运行。
4. 检查 GitHub Secrets。正式 APK 需要 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。Web 需要与 [内置公钥](../shared/release-key.ts) 匹配的 `RELEASE_SIGNING_KEY`。签名材料不得进入 Git、镜像上下文或构建日志。
5. 确认允许发布后再推送新标签。Web 清单与 Android 签名通过后才推送镜像。GHCR 和 GitHub Release 分别写入，若后一步失败，请先核对镜像标签与已上传文件再处理，避免移动已发布标签。
6. 校验下载的清单签名、压缩包 SHA-256、两个镜像平台、APK 签名与覆盖安装。保留发布说明中的 `<!-- subpulse-web: yes -->` 或 `<!-- subpulse-web: none -->`，让 Web 更新检查识别发布范围。

## 本地验证注意事项

- Node.js 24 的 SQLite 测试需要可写的短路径。在 Windows 临时目录过长时，可在当前 PowerShell 会话中将 `TEMP` 与 `TMP` 指向仓库内的 `build/test-tmp` 目录。
- 生成 Web 升级包用 `npm run package:tarball`。打包脚本会拒绝含有 `local/` 的工作区，请在干净检出中执行，不要删除个人配置。
- 打包文件名保留 `calends-X.Y.Z.tar.gz` 以兼容更新器。未签名的本地测试包不能作为正式更新使用。

## 1.3.3 专项验收

- 确认两端读取同一份计费 JSON，跨午夜、优惠到期、退款和缺汇率均通过。
- 用虚构账本检查月历首日、第 30 天及第 31 天，覆盖中英、窄屏和桌面。分别核对余额不足、缺汇率和未关联余额。
- 在专用模拟器上检查解绑后的导出、取消、目标不可写和拒绝记录。确认文件不含连接凭据，队列未被导出操作修改。
- 分别关闭通知权限和提醒渠道，检查设置引导。恢复后连续测试两次，通知栏应只保留一条测试提醒。单独验证实际闹钟。
