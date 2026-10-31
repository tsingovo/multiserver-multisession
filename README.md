# MultiServer

Minecraft **1.21.11 / Fabric** 客户端模组。一个游戏窗口最多同时保持四个服务器会话在线，用 **Alt + ← / →** 切换当前操作的服务器。

## 安装与使用

1. 将 `multiserver-0.1.0-alpha.9.jar` 和 Fabric API 放入游戏实例的 `mods`
2. 正常进入第一个服务器
3. 在暂停菜单中点击`服务器会话`
4. 在 2 × 2 的四个连接位中点击空闲位的`连接服务器`，从原有服务器列表选择服务器
5. 按 **Alt + ← / →** 在已连接的服务器间循环切换

## 构建

```powershell
.\gradlew.bat build
```

可安装的模组位于 `build/libs/multiserver-0.1.0-alpha.9.jar`

开发客户端：

```powershell
.\gradlew.bat runClient
```

## 集成测试

```powershell
.\scripts\test-integration.ps1
```