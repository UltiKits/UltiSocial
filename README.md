# UltiSocial - Minecraft 好友系统插件

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.1.0%2B-blue)](https://github.com/UltiKits/UltiTools-Reborn)

UltiSocial 是一个基于 UltiTools-API 框架开发的 Minecraft 好友系统插件，提供完整的好友管理、私聊、传送和黑名单功能。

## ✨ 功能特性

### 🤝 好友系统

- **好友请求**: 发送、接受、拒绝好友请求
- **好友管理**: 添加、删除好友，支持收藏功能
- **好友列表**: 美观的 GUI 界面，分页显示，区分在线/离线状态
- **上下线通知**: 好友上下线时自动提醒

### 💬 社交功能

- **私聊系统**: 只允许好友之间私聊，保护玩家隐私
- **好友传送**: 一键传送到好友位置，支持冷却时间设置
- **游戏模式显示**: 在好友列表中显示在线好友的游戏模式

### 🚫 黑名单系统
- **双向屏蔽**: 拉黑后双方都无法发送好友请求
- **自动解除**: 拉黑时自动解除已有的好友关系
- **无上限**: 黑名单数量不限制
- **独立管理**: 专属黑名单 GUI 界面

## 📦 安装

1. 使用 Paper 26.3 与 Java 25，并安装 UltiTools-API 7.1.0 或更高版本。本模块声明 `api-version: 710`，更早的框架会拒绝加载它
2. 将 `UltiSocial.jar` 放入 `plugins/UltiTools/plugins/` 目录
3. 重启服务器以加载模块（`/ul reload` 只重新读取配置，不会加载新的模块 jar）

## 📝 命令

| 命令 | 描述 | 权限 |
|------|------|------|
| `/friend` | 打开好友列表 GUI | `ultisocial.friend` |
| `/friend list` | 文字列出所有好友 | `ultisocial.friend` |
| `/friend add <玩家>` | 发送好友请求 | `ultisocial.friend` |
| `/friend accept <玩家>` | 接受好友请求 | `ultisocial.friend` |
| `/friend deny <玩家>` | 拒绝好友请求 | `ultisocial.friend` |
| `/friend remove <玩家>` | 删除好友 | `ultisocial.friend` |
| `/friend tp <好友>` | 传送到好友位置 | `ultisocial.friend.tp` |
| `/friend msg <好友> <消息>` | 向好友发送私聊 | `ultisocial.friend.msg` |
| `/friend requests` | 查看待处理请求 | `ultisocial.friend` |
| `/friend block <玩家>` | 将玩家加入黑名单 | `ultisocial.friend.block` |
| `/friend unblock <玩家>` | 将玩家移出黑名单 | `ultisocial.friend.block` |
| `/friend blocklist` | 打开黑名单 GUI | `ultisocial.friend.block` |
| `/friend help` | 显示帮助信息 | `ultisocial.friend` |

## 🎨 GUI 界面

### 好友列表 (`/friend`)

- **54格界面**: 45个好友位 + 9个导航按钮
- **分页支持**: 自动分页，支持多页浏览
- **颜色区分**:
  - 🟢 绿色玻璃板 = 在线好友
  - 🔴 红色玻璃板 = 离线好友
  - ⭐ 金块 = 收藏的好友
- **操作方式**:
  - 左键点击：传送到好友（在线时）
  - 右键点击：发送私聊（在线时）/ 删除好友（离线时）
  - Shift+左键：收藏/取消收藏
  - Shift+右键：删除好友

### 黑名单管理 (`/friend blocklist`)

- **独立界面**: 专属黑名单管理 GUI
- **玩家信息**: 显示玩家头颅、拉黑时间、拉黑原因
- **快速操作**: 左键点击解除拉黑
- **页面切换**: 支持与好友列表相互切换

## ⚙️ 配置文件

```yaml
# config/social.yml

# Maximum number of friends per player (1-500) / 每位玩家的最大好友数量（1-500）
max_friends: 50

# Friend request timeout in seconds (10-3600) / 好友请求超时时间（秒，10-3600）
request_timeout: 60

# Notify when a friend comes online / goes offline / 好友上线、下线时通知
notifications:
  friend_online: true
  friend_offline: true
  # Opt-in world arrival notices / 主动开启好友进入世界通知
  friend_world_change:
    enabled: false
    # Per arriving player, across worlds; 0 disables throttling / 每位到达玩家跨世界冷却，0 不限流
    cooldown: 30

# Teleporting to friends / 传送到好友
tp_to_friend:
  enabled: true
  # Cooldown in seconds (0-3600) / 冷却时间（秒，0-3600）
  cooldown: 30

# The friend-list title and the messages below are written in the server's language at start-up
# while they still hold built-in text; a value you edit is kept.
# 与 6.x 出厂文案相同的标题和消息按收件人语言显示，不回写配置；你改过的值会保留。
gui_title: "&6好友列表 &7({COUNT}/{MAX})"
messages:
  friend_added: "&a你和 {PLAYER} 成为了好友！"
  friend_removed: "&c你已删除好友 {PLAYER}"
  friend_online: "&a你的好友 {PLAYER} 上线了！"
  friend_offline: "&7你的好友 {PLAYER} 下线了"
  request_sent: "&a已向 {PLAYER} 发送好友请求！"
  request_received: "&e{PLAYER} 想和你成为好友！输入 /friend accept {PLAYER} 接受"
  request_denied: "&c已拒绝 {PLAYER} 的好友请求"
  max_friends_reached: "&c你的好友数量已达上限！"
  already_friends: "&c你已经和 {PLAYER} 是好友了！"
  blocked: "&c无法与 {PLAYER} 进行好友操作，因为存在黑名单关系"
```

### Friend world arrival notifications / 好友进入世界通知

Enable `notifications.friend_world_change.enabled` in `config/social.yml`, then run
`/ul reload UltiSocial`. Only friends already in the destination world are told when a player
switches worlds; neither the arriving player nor friends in other worlds are told. Login and
same-world teleports do not trigger this notice. The message follows the server language:
`Your friend {PLAYER} entered your world ({WORLD})!` in English.

The default is **disabled**, and the old removed `notifications.friend_join_world` key stays
unused (including old `true` values). Its warning now points to the new opt-in setting; this
feature does not migrate or overwrite operator-written config.

`notifications.friend_world_change.cooldown` is 0–3600 seconds (default 30), shared across all
destinations for each arriving player. A suppressed event does not restart the timer; an arrival
with no eligible recipients does not consume it. The cooldown resets on quit or module unload,
and is not a server-wide budget across different players. Set it to 0 to disable throttling.
A value outside 0–3600 (for example `7200`) makes the framework refuse to load the whole module,
so correct it and restart the server.

Blocks in either direction suppress the notice. A recipient who cannot see the arriving player
also receives nothing. Explicitly deny `ultisocial.notify.world` to opt a player out of receiving
**and announcing** world arrivals; unset or granted allows both. This is a permission-provider
preference, not a new `/friend` subcommand or a module-owned preference database. To customise
the message, use the custom-language-file mechanism below (`friend_world_changed`).

在 `config/social.yml` 开启 `notifications.friend_world_change.enabled` 后重载模块即可。
只有目标世界里已有的好友收到通知；登录、同世界传送不通知。旧的 `friend_join_world` 键仍无效。
冷却按到达玩家跨世界计算，默认 30 秒，退出或卸载后重置。双向黑名单、隐藏玩家和显式拒绝
`ultisocial.notify.world` 都会阻止通知；该权限拒绝同时关闭自己的接收和到达公告。

## 🗄️ 数据存储

UltiSocial 支持多种数据存储方式（由 UltiTools-API 统一管理）：

- **JSON**: 文件存储，适合小型服务器
- **SQLite**: 本地数据库，推荐中小型服务器
- **MySQL**: 远程数据库，适合大型服务器/BungeeCord 网络

### 数据表结构

#### friends 表
| 字段 | 类型 | 描述 |
|------|------|------|
| id | INT | 主键 |
| player_uuid | VARCHAR | 玩家 UUID |
| friend_uuid | VARCHAR | 好友 UUID |
| friend_name | VARCHAR | 好友名称 |
| favorite | BOOLEAN | 是否收藏 |
| nickname | VARCHAR | 好友备注 |
| created_time | BIGINT | 添加时间 |

#### friend_requests 表
| 字段 | 类型 | 描述 |
|------|------|------|
| id | INT | 主键 |
| sender_uuid | VARCHAR | 发送者 UUID |
| receiver_uuid | VARCHAR | 接收者 UUID |
| sender_name | VARCHAR | 发送者名称 |
| created_time | BIGINT | 发送时间 |
| status | VARCHAR | 请求状态 |

#### blacklist 表

| 字段 | 类型 | 描述 |
|------|------|------|
| id | INT | 主键 |
| player_uuid | VARCHAR | 玩家 UUID |
| blocked_uuid | VARCHAR | 被拉黑者 UUID |
| blocked_name | VARCHAR | 被拉黑者名称 |
| created_time | BIGINT | 拉黑时间 |
| reason | VARCHAR | 拉黑原因 |

## 🔧 开发者 API

### 获取 FriendService

```java
import com.ultikits.ultitools.UltiTools;
import com.ultikits.plugins.social.service.FriendService;

// 从容器获取服务
FriendService friendService = UltiTools.getInstance()
    .getContext()
    .getBean(FriendService.class);
```

### 主要 API 方法

```java
// 好友关系管理
boolean areFriends(UUID player1, UUID player2);
List<FriendData> getFriends(UUID playerUuid);
void addFriend(UUID playerUuid, UUID friendUuid, String friendName);
void removeFriend(UUID playerUuid, UUID friendUuid);

// 好友请求
boolean sendRequest(UUID senderUuid, String senderName, UUID receiverUuid);
void acceptRequest(UUID senderUuid, UUID receiverUuid);
void denyRequest(UUID senderUuid, UUID receiverUuid);
List<FriendRequestData> getPendingRequests(UUID playerUuid);

// 黑名单功能
boolean addToBlacklist(UUID playerUuid, UUID blockedUuid, String blockedName, String reason);
boolean removeFromBlacklist(UUID playerUuid, UUID blockedUuid);
boolean isBlocked(UUID player1, UUID player2); // 双向检查
boolean isBlockedBy(UUID playerUuid, UUID blockerUuid); // 单向检查
List<BlacklistData> getBlacklist(UUID playerUuid);
```

### 事件监听示例

```java
@EventListener
public void onPlayerJoin(PlayerJoinEvent event) {
    FriendService friendService = UltiTools.getInstance()
        .getContext()
        .getBean(FriendService.class);
    
    List<FriendData> friends = friendService.getFriends(event.getPlayer().getUniqueId());
    // 处理好友逻辑...
}
```

## 🔗 与其他模块集成

### UltiMail 邮件集成
当安装 UltiMail 模块时，好友请求可以通过游戏内邮件通知：

```java
// GameMailService 接口由 UltiMail 实现
// 使用 @Service(priority = 100) 优先级覆盖默认的 NoOp 实现
GameMailService mailService = UltiTools.getInstance()
    .getContext()
    .getHighestPriorityBean(GameMailService.class);

if (mailService.isAvailable()) {
    mailService.sendMail(receiverUuid, "系统", "好友请求", 
        senderName + " 想和你成为好友！", null);
}
```

### TeleportService 传送服务

好友传送功能使用框架提供的 `TeleportService`：

```java
TeleportService teleportService = UltiTools.getInstance()
    .getContext()
    .getBean(TeleportService.class);

// 异步传送，带冷却检查
teleportService.teleport(player, targetPlayer.getLocation());
```

## 📋 权限节点

| 权限节点 | 描述 | 默认 |
|----------|------|------|
| `ultisocial.friend` | 基础好友功能 | true |
| `ultisocial.friend.tp` | 好友传送功能 | true |
| `ultisocial.friend.msg` | 好友私聊功能 | true |
| `ultisocial.friend.block` | 黑名单功能 | true |
| `ultisocial.friend.bypass` | 绕过好友数量限制 | op |
| `ultisocial.notify.world` | Explicit deny opts out of receiving and announcing world arrivals / 显式拒绝则关闭接收与到达公告 | allowed when unset / 未设置时允许 |

## 🌐 多语言支持

模块内置简体中文与英语。在 `plugins/UltiTools/config.yml` 中设 `language: auto` 可按玩家客户端语言显示；也可用 `language: zh` 或 `language: en` 固定语言。控制台与配置注释使用 `fallback-language`；`social.yml` 中匹配任一语言出厂值的标题和消息按收件人的语言显示，不会被模块写回配置。改框架语言后执行 `/ul reload`。

旧 `lang/` 修改不会自动导入。按[迁移对照表](docs/migration-6x-to-7x.md)将自定义值抄到 `plugins/UltiTools/pluginConfig/UltiSocial/messages/<locale>.yml`，改为 MiniMessage 与命名参数，再执行 `/ul reload UltiSocial`。`config/social.yml` 现有自定义标题和消息继续使用 `&` 颜色码与 `{PLAYER}` 等占位符，无须改写。升级前备份模块数据；7.x 写入的物品数据不能用 6.x 读取，回滚时还原升级前的备份。

## ⚠️ Known limitations / 已知限制

When two servers share one MySQL database, a friendship removal or block committed on the **other** server in the short window after a player left-clicks a friend's entry in the friend list and before the queued teleport task runs (normally the next server tick) is not guaranteed to be seen by that queued teleport. Revocations completed before the click are honoured on every server: the teleport is refused (`<name> is not your friend!` for a removal, the configured blocked message for a block), the player does not move and no cooldown is consumed. Revocations made on the same server between the click and the queued task are also honoured.

Operators running several servers on one database need do nothing; if a removal or block must take effect immediately everywhere, the affected players can simply re-open the friend list after the change.

多服共用同一 MySQL 数据库时，玩家点击好友列表条目之后、排队的传送任务执行之前（通常是下一个服务器 tick）的极短窗口内，在**另一台**服务器上完成的删除好友或拉黑操作，不保证被该次传送看到；点击之前完成的撤销在所有服务器上都会生效。

## 📊 变更日志

### 未发布 / Unreleased

- 需要 UltiTools-API 7.1.0 或更高版本（`api-version: 710`）

### v1.0.0 (2026-02-15)

- 🎉 初始版本
- 好友请求系统
- 好友列表 GUI（显示好友游戏模式）
- 收藏功能
- 上下线通知
- ✨ 黑名单系统
  - 双向屏蔽功能
  - 独立黑名单 GUI
  - 拉黑时自动解除好友
- ✨ 好友传送功能（使用框架 TeleportService）
- ✨ 好友私聊功能（`/friend msg`）
- 🔧 命令支持 Tab 补全
- 🔧 中英文语言文件（`zh.yml`、`en.yml`）

#### 基于 UltiTools-API

- 🚀 **Query DSL**: 数据库查询使用 `dataOperator.query().where().eq()`
- 🚀 **@Scheduled 定时任务**: 好友请求过期清理使用 `@Scheduled(period = 1200, async = true)`，无需手动取消
- 🚀 **配置验证**: `@Range` 与 `@NotEmpty`
  - `max_friends`: 1-500
  - `request_timeout`: 10-3600 秒
  - `tp_to_friend.cooldown`: 0-3600 秒
  - 所有消息字段 `@NotEmpty`
- 🚀 **现代基类**: `FriendshipData` / `BlacklistData` 继承 `BaseDataEntity<String>`，`FriendCommand` 继承 `BaseCommandExecutor`

## 🤝 贡献

欢迎提交 Issue 和 Pull Request！

## 📄 许可证

本项目采用 MIT 许可证 - 详见 [LICENSE](LICENSE) 文件

## 🔗 相关链接

- [UltiTools-API 文档](https://docs.ultikits.com)
- [GitHub 仓库](https://github.com/UltiKits/UltiTools-Reborn)
- [问题反馈](https://github.com/UltiKits/UltiTools-Reborn/issues)
