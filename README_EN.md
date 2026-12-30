[简体中文](README.md) · **English**

<p align="center"><img src="logo.svg" width="120" alt="E33Chat"></p>
<h1 align="center">E33Chat</h1>
<p align="center"><em>Rebuilds the vanilla chat HUD in a chat-app style</em></p>

<p align="center">
  <a href="https://github.com/NoWordz/E33Chat-Mod/releases/latest"><strong>GitHub downloads</strong></a> ·
  <a href="https://modrinth.com/mod/e33chat/versions">Modrinth</a> ·
  <a href="https://www.curseforge.com/minecraft/mc-mods/e33chat/files/all">CurseForge</a> ·
  <a href="docs/STATUS.md">Project status</a> ·
  <a href="CHANGELOG.md">Changelog</a> ·
  <a href="https://github.com/NoWordz/E33Chat-Mod/issues">Issues</a>
</p>

## What it is

E33Chat replaces the Minecraft chat input screen with a messaging panel featuring avatars, bubbles and a conversation list. Install it on the client and press your usual chat key (`T` by default). Servers running E33Chat can also offer media hosting and history sync. Groups are off by default. Enable them on the server and add `-De33chat.clientGroups=true` to the client JVM arguments.

This page describes the v3.0.0 preview. Older downloads may have different controls and settings.

## Features

- **Conversations and contacts** — Select an online player in Contacts to start a private chat. Once you exchange messages, the conversation list shows a preview, timestamp and unread count.
- **Mentions and replies** — Left-click an avatar to mention someone or right-click it for player actions. Right-click a message to copy it or quote it in a reply.
- **Images and emotes** — Choose an image from the plus menu, paste it or drag it into the window. Click a thumbnail for a larger view. Send GIFs, custom emotes, kaomoji and saved phrases.
- **Notifications** — See whispers, mentions and quoted replies in HUD banners while the panel is closed. Banners keep text formatting, with separate sound and volume controls.
- **Appearance** — Choose a theme and local wallpaper, then adjust the panel, bubbles and conversation list. The list defaults to 170 and keeps any width you set previously.

## Compatibility

| Minecraft | Loader | Java | Install on | Required mods |
| --- | --- | --- | --- | --- |
| 1.21.1 | Fabric Loader 0.16.0+ | 21 | Client, server optional | Fabric API |
| 1.21.11 | Fabric Loader 0.17.3+ | 21 | Client, server optional | Fabric API |
| 1.21.1 | NeoForge 21.1+ | 21 | Client, server optional | None |
| 1.20.1 | Forge 47+ | 17 | Client, server optional | None |

Place one JAR matching your Minecraft version and loader in your instance’s `mods/` folder. On Fabric, install the matching Fabric API as well.

**Resource pack limitation** — v3.0.0 draws the chat interface and icons with GLSL. Vanilla resource packs can no longer replace the UI textures. Legacy light and dark PNG skins have no effect. Use the theme, bubble colors and wallpaper in the panel settings to customize the interface.

### Optional integrations

E33Chat supports IMBlocker cursor positioning. We tested No Chat Reports on all three targets, Gnetum on NeoForge and FreedomChat on Fabric. Servers that rewrite whispers may need custom message templates.

## Configuration

Open settings from the chat panel to customize appearance, wallpaper, chat, HUD and notifications. Advanced settings control local history and retention.

- Local history is off by default. When enabled, it stores plain text under `e33chat/history/`, separated by world or server.
- Custom emotes and imported wallpapers live in `e33chat/emotes/` and `e33chat/wallpapers/`. Older emotes migrate at the title screen. [Storage paths (Chinese)](docs/client-storage.md)
- Sending an image uploads it to a server with media hosting enabled or to the configured third-party host. Check images for sensitive information before sending.

## Development and building

Validate the targets from the repository root, then use the matching JDK for each build.

```sh
python tools/verify_targets.py
(cd platforms/1.20.1-forge && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.1-fabric && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.11-fabric && bash gradlew test build -PrunTests --no-configuration-cache)
(cd platforms/1.21.1-neoforge && bash gradlew test build -PrunTests --no-configuration-cache)
```

Installable JARs are in each project’s `build/libs/` directory. Skip `-sources.jar`.

## Third-party components and credits

Some UI icons come from [Tabler Icons](https://tabler.io/icons) · [MIT](shared/src/main/resources/META-INF/licenses/Tabler-Icons.txt)

## License

[MIT](LICENSE) © 2026 E33EPUS
