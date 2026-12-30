# E33Chat v3.0.0

2026-12-31 · 预览版，持续开发中。当前公开版为 [v2.4.17](https://github.com/NoWordz/E33Chat-Mod/releases/tag/v2.4.17)。

| 平台 | JDK | 本地测试通过 | 本轮客户端验证 |
| --- | --- | --- | --- |
| Forge 1.20.1 | 17 | 617 | 已部署 |
| Fabric 1.21.1 | 21 | 586 | 已部署，单机发言与界面对照 |
| NeoForge 1.21.1 | 21 | 612 | 已部署 |
| Fabric 1.21.11 | 21 | 586 | 已部署，单机发言、公告、设置、HUD 与资源重载 |

- 四端均执行 `gradlew.bat test build -PrunTests --offline --console=plain`，共 2401 项通过，零失败、零跳过。前三端于 00:27–00:28 完成，Fabric 1.21.11 于 00:44 完成。矩阵、聊天入口和发布脚本检查通过。
- Fabric 1.21.11 的单机测试确认服务端收到消息，客户端显示气泡。与 1.21.1 对照时布局一致，颜色有细微差异。整合包实测反馈为「没太大问题」。多人私聊、图片上传和与 AtomChat 共存的具体交互仍待专项验证。
- 公告通过 [静态公告文件](https://nowordz.github.io/E33Chat-Mod/announcement.json) 更新，已验证客户端收到第 2 期。支持远程公告的旧构建可以接收更新，v2.4.17 无此入口。侧边栏主题按钮可重新打开公告。
- 早期三端双开覆盖会话、私聊、提及、声音、公告已读和主题。另测过 No Chat Reports、NeoForge Gnetum、Fabric FreedomChat、万条历史、动图与并发图片。上述双开与兼容性结果对应早期构建。

- [变更记录](../CHANGELOG.md) · [双语发布说明](../RELEASE_NOTES.md) · [构建记录](https://github.com/NoWordz/E33Chat-Mod/actions/workflows/build.yml)

## 发布工作流

普通推送只构建、测试和预览。版本来自根目录 gradle.properties，目标来自 versions/targets.json。Python 3.11+ 本地构建四端后可运行以下无上传检查。

```sh
python tools/verify_targets.py --matrix-out .gradle/matrix.json
python tools/test_release.py
python tools/publish_stores.py --matrix .gradle/matrix.json
```

只有版本标签触发 GitHub Release。预发布标签只创建 GitHub 预发布。正式标签在 Release 成功后从附件下载并核对 SHA-256 和模组元数据，再分发到两个商店。商店只用双语正文分隔线后的英文段。Fabric 依赖 Fabric API。

在 main 的 Publish store files 选择同版本正式标签、商店和目标，默认只预览。实际提交依赖对应的 MODRINTH_TOKEN 或 CURSEFORGE_TOKEN 仓库 Secret。缺少令牌时自动流程警告并跳过对应平台，手动提交报错。

部分成功时重跑失败的任务，或在手动入口填写原运行的 resume_run_id 恢复对应商店回执。已提交的文件 ID 不代表已公开。上传结果未知时先核对作者后台，不要直接重新发起上传。尚未对 v3.0.0 执行线上发版。
