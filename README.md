# UltiSocial - Minecraft 好友系统插件

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.15.0%2B-blue)](https://github.com/UltiKits/UltiTools-Reborn)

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
- **双向屏蔽**: 拉黑后双方都无法向对方发送好友请求、传送到对方或给对方发私聊
- **自动解除**: 拉黑时自动解除已有的好友关系
- **无上限**: 黑名单数量不限制
- **独立管理**: 专属黑名单 GUI 界面

## 📦 安装

1. 安装 UltiTools-API 7.15.0 或更高版本（UltiTools-API 7.15.0 or later）。本模块声明 `api-version: 71500`，更早的框架会拒绝加载它
2. 将 `UltiSocial.jar` 放入 `plugins/UltiTools/plugins/` 目录
3. 重启服务器以加载模块（`/ul reload` 只重新读取配置，不会加载新的模块 jar）

## 📝 命令

| 命令 | 描述 | 权限 |
|------|------|------|
| `/friend` | 打开好友列表 GUI | `ultisocial.use` |
| `/friend list` | 文字列出所有好友 | `ultisocial.use` |
| `/friend add <玩家>` | 发送好友请求 | `ultisocial.use` |
| `/friend accept <玩家>` | 接受好友请求 | `ultisocial.use` |
| `/friend deny <玩家>` | 拒绝好友请求 | `ultisocial.use` |
| `/friend remove <玩家>` | 删除好友 | `ultisocial.use` |
| `/friend tp <好友>` | 传送到好友位置 | `ultisocial.use` |
| `/friend msg <好友> <消息>` | 向好友发送私聊 | `ultisocial.use` |
| `/friend requests` | 打开好友请求页，接受或拒绝 | `ultisocial.use` |
| `/friend block <玩家>` | 将玩家加入黑名单 | `ultisocial.use` |
| `/friend unblock <玩家>` | 将玩家移出黑名单 | `ultisocial.use` |
| `/friend blocklist` | 打开黑名单 GUI | `ultisocial.use` |
| `/friend help` | 显示帮助信息 | `ultisocial.use` |

## 🎨 GUI 界面

### 好友列表 (`/friend`)

每页最多 8 人。安装界面资源包后，好友卡片显示头像、在线状态和收藏星标。没有资源包时使用普通对话框，操作相同。好友和黑名单的普通对话框默认用白字显示标题、详情和按钮，保留原版文字阴影。自定义好友列表标题沿用服主设置的颜色。
选择好友查看添加时间、在线好友所在世界和游戏模式。详情页可以传送、写私聊、收藏或取消收藏，也可以拉黑对方。好友离线时不能私聊。删除好友需再次确认，返回时保留原页码。
有待处理的请求时，选择请求按钮查看列表。
选择「添加好友」可以点一位在线玩家，或输入名字发送请求，规则与 `/friend add` 相同。不能发送时，页面会说明原因。
详情页的「私聊」会以玩家身份执行 `/friend msg`，效果与手动输入相同。禁言、过滤或记录命令的插件只要能处理手动输入的 `/friend msg`，就同样能处理从页面发出的私聊。

The Message button on a profile runs `/friend msg` as the player. A plugin that mutes, filters or logs the typed command does the same to messages sent from the page.

### 好友请求 (`/friend requests`)

收到请求时不会自动弹窗。聊天栏的消息末尾有「查看请求」按钮，点击后打开请求窗口，可以接受或拒绝。关闭窗口不会答复，请求到期后窗口自动关闭。`/friend accept` 和 `/friend deny` 照旧可用。

### 对你隐藏的好友 / Friends hidden from you

其他插件对某位玩家隐藏了他的好友时，这位好友在他那里按离线显示和处理；这不只包括隐身插件，也包括用同一机制（`hidePlayer`）「隐藏其他玩家」的插件。如果玩家隐身进服时好友仍收到上线通知，请把负责隐藏的插件设置为在进服时隐藏，而不是进服之后。

When another plugin hides a friend from a player, that friend is shown and treated as offline for that player; this covers not only vanish plugins but also plugins that hide other players with the same mechanism (`hidePlayer`). If friends still get the online notice of a player who joins hidden, set the plugin that hides them to do so while they join, not afterwards.

### 旧数据中仍有拉黑关系的好友 / Legacy friendships with a block

新拉黑会删除双方的好友关系。若旧数据中好友关系与拉黑记录同时存在，被拉黑的好友不能再传送过来或发消息，你也不能传送到对方那里或给对方发消息；两人中无论是谁拉黑了对方，效果都一样。这样的好友仍留在 `/friend list` 和好友菜单里，显示为离线，双方也不会收到对方的上线、下线通知。解除拉黑后恢复正常。想彻底解除好友关系，可以用 `/friend remove`，或再执行一次 `/friend block`。传送和私聊时的提示文字是 `config/social.yml` 中的 `messages.blocked`。

Blocking removes the friendship in both directions. For legacy records where both relationships coexist, a friend you have blocked can no longer teleport to you or send you messages, and you cannot teleport to them or send them messages either; it makes no difference which of the two blocked the other. Such a friend stays in `/friend list` and in the friend menu, shown as offline, and neither gets the other's online and offline notices. Everything works again after unblocking. To end the friendship, use `/friend remove`, or `/friend block` once more. The reply to teleports and messages is `messages.blocked` in `config/social.yml`.

### 黑名单管理 (`/friend blocklist`)

- **独立界面**: 专属黑名单管理 GUI
- **玩家信息**: 显示玩家头颅、拉黑时间、拉黑原因
- **拉黑玩家**：选择「拉黑玩家」，点一位在线玩家或输入名字（离线玩家也可以）。确认页会写明后果：好友关系同时解除且不会因解除拉黑而恢复，双方不能互发好友请求和私聊，也不能互相传送
- **解除拉黑**：打开玩家详情，核对时间和原因后选择解除拉黑。
- **页面切换**：从黑名单返回好友列表。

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

# A title or message below that still matches the text shipped with 6.x is shown in the recipient's
# language and is not written back to this file; a value you edit is kept.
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
same-world teleports do not trigger this notice. Each recipient sees the message in their own language
when UltiTools uses `language: auto`, or in the fixed language you set. In English it reads
`Your friend <player> entered your world (<world>)!`.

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
preference, not a new `/friend` subcommand or a module-owned preference database.

To customise the message, set `social.friend.world.changed` in
`plugins/UltiTools/pluginConfig/UltiSocial/messages/en.yml` (English) or `messages/zh.yml` (Chinese) in
the same folder, then run `/ul reload UltiSocial`. Use MiniMessage colours and keep the `<player>` and
`<world>` placeholders:

```yaml
social.friend.world.changed: "<green>Your friend <player> entered your world (<world>)!"
```

在 `config/social.yml` 开启 `notifications.friend_world_change.enabled` 后重载模块即可。
只有目标世界里已有的好友收到通知；登录、同世界传送不通知。旧的 `friend_join_world` 键仍无效。
冷却按到达玩家跨世界计算，默认 30 秒，退出或卸载后重置。双向黑名单、隐藏玩家和显式拒绝
`ultisocial.notify.world` 都会阻止通知；该权限拒绝同时关闭自己的接收和到达公告。
UltiTools 使用 `language: auto` 时，通知按每位收件人的语言显示；设为固定语言时使用该语言。
要自定义文案，请在 `plugins/UltiTools/pluginConfig/UltiSocial/messages/zh.yml`（中文）或同目录的 `en.yml`（英文）中设置
`social.friend.world.changed`，再执行 `/ul reload UltiSocial`。颜色使用 MiniMessage 格式，保留 `<player>` 和 `<world>` 占位符：

```yaml
social.friend.world.changed: "<green>你的好友 <player> 进入了你所在的世界（<world>）！"
```

## 🗄️ 数据存储

UltiSocial 支持多种数据存储方式（由 UltiTools-API 统一管理）：

- **JSON**: 文件存储，适合小型服务器
- **SQLite**: 本地数据库，推荐中小型服务器
- **MySQL**: 远程数据库，适合大型服务器/BungeeCord 网络

### 数据表结构

模块保存两张表。下表的类型是 Java 字段类型；在 SQLite 和 MySQL 中，这些列都使用框架默认的 `VARCHAR(255)`。`id` 由框架在插入时生成，是 UUID 字符串。

#### friendships 表

一段好友关系存两行，双方各一行。

| 字段 | 类型 | 描述 |
|------|------|------|
| id | String | 主键 |
| player_uuid | String | 玩家 UUID |
| friend_uuid | String | 好友 UUID |
| friend_name | String | 好友名称 |
| created_time | long | 添加时间（毫秒时间戳） |
| nickname | String | 好友备注，可为空 |
| favorite | boolean | 是否收藏 |

#### blacklist 表

一次拉黑存一行，只记录拉黑方向。

| 字段 | 类型 | 描述 |
|------|------|------|
| id | String | 主键 |
| player_uuid | String | 拉黑者 UUID |
| blocked_uuid | String | 被拉黑者 UUID |
| blocked_name | String | 被拉黑者名称 |
| created_time | long | 拉黑时间（毫秒时间戳） |
| reason | String | 拉黑原因，可为空 |

待处理的好友请求只保存在内存中，不写入数据库，服务器重启后会清空。

## 🔧 开发者 API

### 获取 FriendService

UltiSocial 加载后，从它自己的容器获取 `FriendService`。

```java
import com.ultikits.ultitools.UltiTools;
import com.ultikits.plugins.social.service.FriendService;

FriendService friendService = UltiTools.getInstance()
    .getPluginManager().getPluginList().stream()
    .filter(module -> "UltiSocial".equals(module.getPluginName()))
    .findFirst()
    .orElseThrow(() -> new IllegalStateException("UltiSocial is not loaded"))
    .getBeanRegistry().getBean(FriendService.class);
```

### 主要 API 方法

调用 `sendRequest(sender, receiver)` 发送好友请求。接收方可用发送者的玩家名调用
`acceptRequest(receiver, senderName)` 接受待处理请求，或用 `denyRequest(receiver, senderName)` 拒绝。接受请求会为双方建立好友关系。

```java
// Friendships
boolean areFriends(UUID player1, UUID player2);
List<FriendshipData> getFriends(UUID playerUuid);
boolean removeFriend(Player player, String friendName);

// Friend requests
boolean sendRequest(Player sender, Player receiver);
boolean acceptRequest(Player receiver, String senderName);
boolean denyRequest(Player receiver, String senderName);
List<FriendRequest> getPendingRequests(UUID playerUuid);

// Blacklist
boolean addToBlacklist(UUID blockerUuid, UUID blockedUuid, String blockedName, String reason);
boolean removeFromBlacklist(UUID blockerUuid, UUID blockedUuid);
boolean isBlocked(UUID player1, UUID player2); // Checks both directions
boolean isBlockedBy(UUID blockerUuid, UUID blockedUuid); // Checks whether the first player blocked the second
List<BlacklistData> getBlacklist(UUID playerUuid);
```

### 事件监听示例

用上面取得的服务创建 `FriendJoinListener`，再通过 Bukkit 的 `registerEvents` 注册监听器。

```java
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import java.util.List;

public class FriendJoinListener implements Listener {
    private final FriendService friendService;

    public FriendJoinListener(FriendService friendService) {
        this.friendService = friendService;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        List<FriendshipData> friends = friendService.getFriends(event.getPlayer().getUniqueId());
        // Use the player's friend list here.
    }
}
```

## 🔗 与其他模块集成

### UltiMail 邮件集成
当安装 UltiMail 模块时，好友请求可以通过游戏内邮件通知：

```java
GameMailService mailService = UltiTools.getInstance()
    .getPluginManager().getPluginList().stream()
    .filter(module -> "UltiMail".equals(module.getPluginName()))
    .findFirst()
    .flatMap(module -> module.getBeanRegistry().getOrderedBeansOfType(GameMailService.class).stream().findFirst())
    .orElse(null);

if (mailService != null && mailService.isAvailable()) {
    mailService.sendMail(null, "系统", receiverName, "好友请求",
        senderName + " 想和你成为好友！");
}
```

### TeleportService 传送服务

好友传送功能使用框架提供的 `TeleportService`。
`teleport` 在调用线程上同步执行。好友传送的冷却由调用方处理，UltiSocial 的好友命令和菜单都会在调用前检查冷却。

```java
TeleportService teleportService = UltiTools.getInstance()
    .getDependenceManagers().getContext()
    .getBean(TeleportService.class);

teleportService.teleport(player, targetPlayer.getLocation());
```

## 📋 权限节点

| 权限节点 | 描述 | 默认 |
|----------|------|------|
| `ultisocial.use` | 所有 `/friend` 命令 | 仅 OP（非 OP 玩家需要显式授予此权限） |
| `ultisocial.notify.world` | Explicit deny opts out of receiving and announcing world arrivals / 显式拒绝则关闭接收与到达公告 | allowed when unset / 未设置时允许 |

## 🌐 多语言支持

模块内置简体中文与英语。在 `plugins/UltiTools/config.yml` 中设 `language: auto` 可按玩家客户端语言显示；也可用 `language: zh` 或 `language: en` 固定语言。控制台与配置注释使用 `fallback-language`；`social.yml` 中匹配任一语言出厂值的标题和消息按收件人的语言显示，不会被模块写回配置。改框架语言后执行 `/ul reload`。

旧 `lang/` 修改不会自动导入。按[迁移对照表](docs/migration-6x-to-7x.md)将自定义值抄到 `plugins/UltiTools/pluginConfig/UltiSocial/messages/<locale>.yml`，改为 MiniMessage 与命名参数，再执行 `/ul reload UltiSocial`。`config/social.yml` 现有自定义标题和消息继续使用 `&` 颜色码与 `{PLAYER}` 等占位符，无须改写。升级前备份模块数据；7.x 写入的物品数据不能用 6.x 读取，回滚时还原升级前的备份。

## ⚠️ Known limitations / 已知限制

UltiSocial rechecks the stored friendship and both block directions when a queued friend-list teleport runs. Timing across two Paper servers sharing one MySQL database has not been verified on live servers. Do not rely on a removal or block on another server to cancel a teleport already queued; the check and the teleport are not atomic across servers.

After changing a friendship or block on another server, close and reopen the friend list before starting another teleport rather than continuing from a stale menu.

排队的好友传送执行时会重查数据库中的好友关系和双向黑名单。两台 Paper 共用一个 MySQL 数据库时的时序尚未真机验证；不要依赖另一台服务器上的删除好友或拉黑操作取消已经排队的传送。跨服修改关系后，请关闭并重新打开好友列表，再发起新的传送。

A renamed player keeps their old name in other players' friend lists and blocklists until they join this server again. Until then, commands accept only the old name. If several servers share one database, joining any of them updates the stored name. On the other servers, `/friend msg`, `tp`, `remove` and `unblock` then accept only the new name, but `/friend list`, tab completion and the menus can keep showing the old one until you rejoin or use one of those commands (`unblock` refreshes the blocklist, the others the friend list).

玩家改名后，再次进入本服务器之前，在其他玩家的好友列表和黑名单中仍显示旧名字，命令也只认旧名字。多台服务器共用一个数据库时，改名的玩家进入其中任何一台，存储的名字就会更新。此后在其他服务器上，`/friend msg`、`tp`、`remove`、`unblock` 只认新名字，但 `/friend list`、Tab 补全和菜单可能仍显示旧名字，直到您重新进服或用过其中一个命令（`unblock` 刷新黑名单，其余刷新好友列表）。

While a player is hidden from you on their first visit to the server, you cannot block them unless they are already your friend. You get the same reply as for a name that never joined. You can block them once you can see them or after they have left.

玩家第一次进服时如果对您隐身，您暂时不能拉黑对方（已是好友的除外），得到的回复与从未进过服的名字相同。看得见对方之后，或对方离开服务器之后，就可以拉黑。

## 📊 变更日志

### v5.1.0 (2027-01-01)

- 好友和黑名单的普通对话框默认使用白色标题、详情和按钮文字。自定义好友列表标题和文案不会被覆盖，面板配色保持不变
- 完整内容见 [CHANGELOG.md](CHANGELOG.md#510---2027-01-01)

### v5.0.0 (2026-12-31)

- 好友列表和黑名单改为对话框，每页最多 8 人，在对话框中删除好友需要再次确认
- 客户端无法显示对话框时，可用 `/friend list` 查看文字好友列表
- 需要 UltiTools-API 7.15.0 或更高版本
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v4.0.4 (2026-12-26)

- 拉黑的好友不能再传送过来或发消息，反过来也一样；这样的好友仍在列表里，显示为离线，解除拉黑后恢复
- 对已在黑名单中的玩家再执行一次 `/friend block`，会一并解除仍然保存着的好友关系
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v4.0.3 (2026-12-26)

- 对某位玩家隐藏的好友，在他那里按离线显示和处理；能看见这位好友的玩家不受影响
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v4.0.2 (2026-12-25)

- 改名的玩家再次进服后，好友命令、补全和菜单都改用新名字；更新前就改过名的玩家，更新后也要再进服一次
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v4.0.1 (2026-12-25)

- `/friend block` 查询没有缓存的名字时，不再让服务器停下来等待
- 好友列表中，没有待处理请求时的玻璃板点击后不再关闭菜单
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v4.0.0 (2026-12-24)

- 此版本使用 UltiTools-API 7.8.0。
- 拉黑会取消双方待处理的请求，接受请求时会检查拉黑关系
- 完整内容见 [CHANGELOG.md](CHANGELOG.md)

### v3.0.0 (2026-12-07)

- 基于 UltiTools-API 7.1.0（`api-version: 710`）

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
