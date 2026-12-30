# E33Chat v3.0.0

2026-12-30 · 开发版，尚未发布。当前公开版为 [v2.4.17](https://github.com/NoWordz/E33Chat-Mod/releases/tag/v2.4.17)。

| 平台 | JDK | 本地测试 | 双开验证 |
| --- | --- | --- | --- |
| Forge 1.20.1 | 17 | 613 | 通过 |
| Fabric 1.21.1 | 21 | 582 | 通过 |
| NeoForge 1.21.1 | 21 | 608 | 通过 |

- 三端隔离双开覆盖会话、私聊和提及、声音事件、公告已读和主题。富文本由测试探针注入通知入口。
- 前一轮分别验证三端 NCR、NeoForge Gnetum、Fabric FreedomChat、万条历史、动图和并发图片。未覆盖所有插件服、长期帧率或输入法候选窗。
- 双开后调整了发布脚本并移除 Gradle 商店插件，三端重新执行 cleanTest test build -PrunTests --no-configuration-cache。新版构建流程的产物未重复双开。
- [变更记录](../CHANGELOG.md) · [双语发布说明](../RELEASE_NOTES.md) · [构建记录](https://github.com/NoWordz/E33Chat-Mod/actions/workflows/build.yml)

## 发布工作流

普通推送只构建、测试和预览。版本来自根目录 gradle.properties，目标来自 versions/targets.json。Python 3.11+ 本地构建三端后可运行以下无上传检查。

```sh
python tools/verify_targets.py --matrix-out .gradle/matrix.json
python tools/test_release.py
python tools/publish_stores.py --matrix .gradle/matrix.json
```

只有版本标签触发 GitHub Release。预发布标签只创建 GitHub 预发布。正式标签在 Release 成功后从附件下载并核对 SHA-256 和模组元数据，再分发到两个商店。商店只用双语正文分隔线后的英文段。Fabric 依赖 Fabric API。

在 main 的 Publish store files 选择同版本正式标签、商店和目标，默认只预览。实际提交依赖对应的 MODRINTH_TOKEN 或 CURSEFORGE_TOKEN 仓库 Secret。缺少令牌时自动流程警告并跳过对应平台，手动提交报错。

部分成功时重跑失败的任务，或在手动入口填写原运行的 resume_run_id 恢复对应商店回执。已提交的文件 ID 不代表已公开。上传结果未知时先核对作者后台，不要直接重新发起上传。尚未对 v3.0.0 执行线上发版。
