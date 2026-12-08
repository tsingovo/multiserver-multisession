# MultiServer

Minecraft **1.21.11 / Fabric** 客户端模组。在同一个游戏窗口中保持多个会话，用 **Alt + ← / →** 切换当前操作的服务器或单人世界。默认共 4 个连接位。

## 安装与使用

1. 将 `multiserver-0.1.0-alpha.9+local-slots.2.jar` 和 Fabric API 放入游戏实例的 `mods`，不要同时保留旧版 MultiServer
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

## 构建

```powershell
.\gradlew.bat build
```

可安装的模组位于 `build/libs/multiserver-0.1.0-alpha.9+local-slots.2.jar`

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
