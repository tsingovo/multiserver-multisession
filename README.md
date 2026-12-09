# MultiServer

Minecraft **1.21.11 / Fabric** 客户端模组。在同一个游戏窗口中保持多个会话，用 **Alt + ← / →** 切换当前操作的服务器或单人世界。默认共 4 个连接位。

## 安装与使用

1. 将 `multiserver-0.1.0-alpha.9+local-slots.5.jar` 和 Fabric API 放入游戏实例的 `mods`，不要同时保留旧版 MultiServer
2. 正常进入第一个服务器或单人世界
3. 在暂停菜单中点击`服务器会话`
4. 空闲位左侧的`单人游戏`打开原版存档列表；右侧的`连接服务器`打开服务器列表。仅浏览或取消不会占用连接位
5. 按 **Alt + ← / →** 在已连接的会话间循环切换，也可按 **F6** 打开会话面板。连接位超过一屏时，用面板顶部的左右箭头翻页

## 修改连接位数量

装有 [Mod Menu](https://modrinth.com/mod/modmenu/version/cLkYaVuL) 时，打开 **模组菜单 → MultiServer → 配置**，输入 **1–64** 的整数，点击**完成**。上限立即生效并写入文件；按取消或 Esc 不保存。把上限调到低于当前在线数量不会踢人：原有会话仍可切换和断开，在数量降到上限以下之前不能再增加连接。

不安装 Mod Menu 也能用：首次启动会在**当前游戏实例**的 `config/multiserver.properties` 自动生成配置。例如要同时保留 8 个会话：

```properties
maxSessions=8
```

手动编辑文件后重启游戏生效。缺项、无效或越界时回退为 **4**，启动时不会覆盖已有文件。单人存档和远程服务器各占一个连接位；调高上限不会预先启动世界，但实际同时在线的世界越多，占用的内存和 CPU 越多。

## 正版会话失效时，不退出其他服务器

要在游戏中重新登录，可提前在同一 Fabric 1.21.11 实例安装 [Auth Me](https://modrinth.com/mod/auth-me/version/fmliMC7y)（可选）。无需升级 PCL。加入新服务器时，如果是游戏客户端向官方服务验证后确认会话无效，MultiServer 只回收失败的连接位，并保留原版错误界面及 Auth Me 的**重新登录**按钮。

点击**重新登录 → Microsoft**，在微软官方网页用**同一个正版账号**完成登录，再手动重试目标服务器。其他已连接的服务器不会因为这个操作被 MultiServer 主动断开或重连。也可以从原版多人服务器列表打开 Auth Me。认证服务停机、网络故障、封禁、白名单和服务器拒绝连接不是令牌过期；重新登录不能代替这些检查。

MultiServer 不读取 PCL 的账号文件，不处理或保存登录令牌。不安装认证组件时不会自动刷新凭据；也不能给已经运行的游戏热安装这些模组。

## 切服时的服务器资源包

模组按已连接会话的**有效资源包组合及顺序**在内存中保留资源。先分别进入 A、B 两个服，等它们的包加载完毕；在资源包和相关设置没有变化时，再切回 A、B 应复用已经加载的纹理、模型和字体，不再完整重载。切换世界时重绘区块仍是正常行为。第一次遇到一个新组合、服务器更换资源包、修改字体过滤选项或按 F3+T 后，仍可能需要重载。关闭游戏不会保留这些内存快照。

这个缓存来自[上游初版](https://github.com/wiyuka-owo/multiserver/tree/d010f43)。`.3` 修复了与 ImmediatelyFast 1.14.3 的一个冲突：有的服自带文字着色器，有的没有，切换时 ImmediatelyFast 会重新应用相同的字体选项；以前 MultiServer 会误以为用户改了选项，清掉其他服的缓存。现在区分真正的选项变更，并随包恢复字体图集的运行状态。两服对照中，上游初版预热后连续切回三次，每次完整重载一次；修复版的四服测试则在预热后复用了原 GPU 图集，没有完整重载。排查时可在当前实例的 `logs/latest.log` 搜索 `Restored cached resources`（命中）、`Resource bank miss` 或 `Invalidating`。

首次进服或打开 Flashback 回放时，如果需要重载服务器资源包，仍由 Minecraft 显示原版 Mojang 加载界面。MultiServer 不替换或跳过这个动画；切回已经预热的服务器且缓存命中时，不触发完整资源重载，自然也没有这段动画。

## Flashback 录像（可选）

支持 Minecraft 1.21.11 的 **Flashback 0.39.10**。不装 Flashback 也能切服，但不会生成录像。不要同时启用旧的 `multiserver_flashback_guard`。在 **模组菜单 → MultiServer → 配置** 里切换录像方式并点击**完成**，或在 `config/multiserver.properties` 设置 `recordingMode` 后重启：

| 设置 | 切服时 | 断开时 |
| --- | --- | --- |
| `all` 各服独立录制（默认） | 所有连接各录各的；不在前台的服也继续录 | 主动断开该服才询问是否保存；掉线或正常退出游戏自动保存 |
| `foreground` 仅录当前视角 | 自动保存离开服的这一段，开始录当前服；返回同一连接时自动开始下一段 | 自动保存当前段，不录后台 |
| `off` 不录制 | 不启动录像 | 不弹框；改成此模式之前已录的内容会保存 |

录像保存为当前实例 `flashback/replays/` 下的标准 Flashback ZIP，可从 Flashback 的回放列表打开；前台模式的 `part 1`、`part 2` 是两个可独立播放的文件，不会改写或拼接旧录像。后台记录的是该会话收到的世界和人物状态，不是另一个窗口的屏幕视频。同时录制多个服会增加 CPU、内存与磁盘用量。

**回放里自己的帽子或袖子不见了？** `.4` 会在新录像的关键帧和状态变化时写入录制者的七个皮肤部件开关，包括全部关闭的情况。旧录像如果没有录下这些开关，就无法推断当时哪些部件打开；可以在 Flashback 编辑器中选中该玩家，打开 **Model Parts → Override**，勾选 **Hat** 或其他想显示的部件。这只调整该玩家在回放里的显示，不用重录，也不用改原始 ZIP。

## 构建

```powershell
.\gradlew.bat build
```

可安装的模组位于 `build/libs/multiserver-0.1.0-alpha.9+local-slots.5.jar`。Flashback 的构建元数据要求 Loom 1.17；开发使用 **Gradle 9.7.1**。若本机把 Wrapper 固定到旧版本的离线 ZIP，请改用 9.7.1 的 Gradle，或更新自己的本地镜像路径。可用 `-PflashbackJar=<本机 Flashback 0.39.10 原始 JAR>` 代替构建时从 Modrinth 解析依赖；成品不会内嵌 Flashback。

开发客户端：

```powershell
.\gradlew.bat runClient
```

## 集成测试

```powershell
.\scripts\test-integration.ps1
```

单独验证设置与登录失败恢复时，沿用上述脚本准备的本地测试服务端：

```powershell
.\gradlew.bat -PsettingsOnly -PwithModMenu runClientGameTest
```

测试只向回环地址连接，在测试客户端模拟凭据被拒绝，不需要真人登录。省略 `-PwithModMenu` 可验证不安装 Mod Menu 的情况。

兼容性测试使用独立游戏目录，不需要启动 PCL。用 `-PfeaturesOnly -PcompatMods=<ImmediatelyFast 测试模组目录>` 跑四服资源包测试；用 `-PflashbackOnly -PcompatMods=<Flashback 测试模组目录>` 跑三种录制策略及原生回放。两个目录分别提供对应版本的真实模组及其运行依赖。两者都使用上面的 `runClientGameTest` 任务，必须分开运行。
