**简体中文** · [English](README_EN.md)

<p align="center"><img src="logo.svg" width="120" alt="E33Chat"></p>
<h1 align="center">E33Chat</h1>
<p align="center"><em>在 Minecraft 里像用聊天应用一样看公屏、聊私信、发图片。</em></p>

<p align="center">
  <a href="https://github.com/NoWordz/E33Chat-Mod/releases/latest"><strong>GitHub 下载</strong></a> ·
  <a href="https://modrinth.com/mod/e33chat/versions">Modrinth</a> ·
  <a href="https://www.curseforge.com/minecraft/mc-mods/e33chat/files/all">CurseForge</a> ·
  <a href="docs/STATUS.md">项目状态</a> ·
  <a href="CHANGELOG.md">更新日志</a> ·
  <a href="https://github.com/NoWordz/E33Chat-Mod/issues">问题反馈</a>
</p>

## 这是什么

E33Chat 把 Minecraft 的聊天框换成带头像、气泡和会话列表的聊天面板。客户端装好后，按原版聊天键（默认 `T`）就能打开。服务器也安装 E33Chat 后，可以启用媒体托管和历史消息回填。群聊默认关闭，需服务端启用群聊并在客户端添加 JVM 参数 `-De33chat.clientGroups=true`。

本文介绍 v3.0.0 预览版，下载页上的旧版界面和设置可能不同。

## 主要功能

- **会话与联系人**　在联系人里选择在线玩家就能私聊，聊过的人会出现在会话列表里。卡片显示最新消息、时间和未读数。
- **提及与引用**　左键点击头像提及玩家，右键点击头像查看玩家操作。右键点击消息可以复制或引用，回复时能看到原文。
- **图片与表情**　从加号菜单选择图片，也可以粘贴或拖入图片。聊天里显示缩略图，点开可查看大图。支持 GIF、自定义表情包、颜文字和常用语。
- **通知**　离开聊天面板后可以通过 HUD 横幅查看私聊、提及和引用。横幅保留消息样式，提示音和音量可单独设置。
- **外观**　选择主题和本地壁纸，调整面板、气泡与会话栏。会话栏默认宽度为 170，已有自定义宽度会保留。

## 兼容性

| Minecraft | 加载器 | Java | 安装侧 | 必需前置 |
| --- | --- | --- | --- | --- |
| 1.21.1 | Fabric Loader 0.16.0+ | 21 | 客户端，服务端可选 | Fabric API |
| 1.21.11 | Fabric Loader 0.17.3+ | 21 | 客户端，服务端可选 | Fabric API |
| 1.21.1 | NeoForge 21.1+ | 21 | 客户端，服务端可选 | 无 |
| 1.20.1 | Forge 47+ | 17 | 客户端，服务端可选 | 无 |

选择与游戏版本和加载器匹配的一个 JAR，放进当前实例的 `mods/` 目录。使用 Fabric 时还需安装对应版本的 Fabric API。

**资源包限制**　v3.0.0 使用 GLSL 绘制聊天界面和图标，不再支持通过原版资源包替换界面贴图。旧版深浅色 PNG 皮肤不会生效。要改变外观，请使用面板里的主题、气泡配色和壁纸设置。

### 可选联动

支持 IMBlocker 输入法定位。已在三端分别测试 No Chat Reports，并在 NeoForge 测试 Gnetum、在 Fabric 测试 FreedomChat。服务器插件改写私聊格式时，可能需要调整消息模板。

## 配置

从聊天面板进入设置。可以分别调整外观、壁纸、聊天、HUD 和通知，在高级设置里开启本地历史并选择保留时间。

- 本地历史默认关闭，启用后以明文保存在实例的 `e33chat/history/` 下，按世界或服务器分开。
- 自定义表情和导入的壁纸分别保存在 `e33chat/emotes/` 和 `e33chat/wallpapers/`。旧版表情会在进入标题页时迁移。[配置与数据目录](docs/client-storage.md)
- 发送图片时，文件会交给启用媒体托管的服务器或配置的第三方图床。发送前请确认图片里没有敏感信息。

## 开发与构建

在仓库根目录校验目标，再用对应的 JDK 构建需要的平台。

```sh
python tools/verify_targets.py
(cd platforms/1.20.1-forge && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.1-fabric && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.11-fabric && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.1-neoforge && bash gradlew test build -PrunTests --no-configuration-cache)
```

安装包位于各平台的 `build/libs/` 目录。请勿安装 `-sources.jar`。

## 第三方组件与致谢

部分界面图标来自 [Tabler Icons](https://tabler.io/icons) · [MIT](shared/src/main/resources/META-INF/licenses/Tabler-Icons.txt)

## 许可证

[MIT](LICENSE) © 2026 E33EPUS
