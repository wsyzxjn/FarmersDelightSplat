# FarmersDelightSplat

Farmer's Delight 纯服务端增强。自定义内容经 Polymer 伪装，原版客户端即可游玩。

| 组件 | 版本 |
| --- | --- |
| Minecraft | 26.2 |
| Java | 25 |
| Fabric Loader | 0.19.3 |
| Fabric API | 0.155.0+26.2 |

```bash
./gradlew build
```

推到 `main` 且 `mod_version` 是新版本时，CI 会发布 GitHub Release：

`https://github.com/wsyzxjn/FarmersDelightSplat/releases/download/vX.Y.Z/FarmersDelightSplat-X.Y.Z.jar`

SFCraft 用 packwiz 按这个 URL 钉死版本。换版本后在 sfcraft 里执行：

```bash
cd server-deploy/pack
packwiz url add FarmersDelightSplat \
  https://github.com/wsyzxjn/FarmersDelightSplat/releases/download/vX.Y.Z/FarmersDelightSplat-X.Y.Z.jar
```
