# fd-splat

Farmer's Delight 纯服务端增强：腐烂番茄命中方块时留下临时番茄汁印记。原版客户端通过 Polymer 资源包渲染。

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

`https://github.com/TsukaStore/fd-splat/releases/download/vX.Y.Z/fd-splat-X.Y.Z.jar`

SFCraft 用 packwiz 按这个 URL 钉死版本。换版本后在 sfcraft 里执行：

```bash
cd server-deploy/pack
packwiz url add fd-splat \
  https://github.com/TsukaStore/fd-splat/releases/download/vX.Y.Z/fd-splat-X.Y.Z.jar
```
