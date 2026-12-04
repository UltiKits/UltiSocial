# Migrating UltiSocial messages from 6.x to 7.x

Copy only your customized text to the matching `messages/en.yml` or `messages/zh.yml` override under `plugins/UltiTools/pluginConfig/UltiSocial/`. Use the new keys below and MiniMessage formatting (for example, `<green>` instead of `&a`). Change placeholders such as `{PLAYER}` to `<player>`. Literal angle brackets in usage examples must be escaped. Reload with `/ul reload UltiSocial`. Old `lang/` overrides are not loaded or converted.

The existing `config/social.yml` title and message settings still use legacy `&` colors and `{PLAYER}`, `{COUNT}`, and `{MAX}`. Do not convert those settings to MiniMessage. Back up the module directory before upgrading.

| New key | Old Chinese | Old English |
| --- | --- | --- |
| `social.social.enabled` | `UltiSocial 已启用！` | `UltiSocial has been enabled!` |
| `social.friend.added` | `&a你和 {PLAYER} 成为了好友！` | `&aYou and {PLAYER} are now friends!` |
| `social.friend.removed` | `&c你已删除好友 {PLAYER}` | `&cYou have removed {PLAYER} from your friends` |
| `social.friend.online` | `&a你的好友 {PLAYER} 上线了！` | `&aYour friend {PLAYER} is now online!` |
| `social.friend.offline` | `&7你的好友 {PLAYER} 下线了` | `&7Your friend {PLAYER} has gone offline` |
| `social.friend.world.changed` | `&a你的好友 {PLAYER} 进入了你所在的世界（{WORLD}）！` | `&aYour friend {PLAYER} entered your world ({WORLD})!` |
| `social.request.sent` | `&a已向 {PLAYER} 发送好友请求！` | `&aFriend request sent to {PLAYER}!` |
| `social.request.received` | `&e{PLAYER} 想和你成为好友！输入 /friend accept {PLAYER} 接受` | `&e{PLAYER} wants to be your friend! Type /friend accept {PLAYER} to accept` |
| `social.request.denied` | `&c已拒绝 {PLAYER} 的好友请求` | `&cYou denied {PLAYER}'s friend request` |
| `social.max.friends.reached` | `&c你的好友数量已达上限！` | `&cYou have reached the maximum number of friends!` |
| `social.already.friends` | `&c你已经和 {PLAYER} 是好友了！` | `&cYou are already friends with {PLAYER}!` |
| `social.no.pending.request` | `&c没有来自 {PLAYER} 的好友请求！` | `&cNo pending friend request from {PLAYER}!` |
| `social.request.expired` | `&c好友请求已过期或不存在！` | `&cFriend request has expired or does not exist!` |
| `social.request.not.exist` | `&c好友请求不存在！` | `&cFriend request does not exist!` |
| `social.already.sent.request` | `&c你已经向 {PLAYER} 发送过好友请求了！` | `&cYou have already sent a friend request to {PLAYER}!` |
| `social.not.friend` | `&c{PLAYER} 不是你的好友！` | `&c{PLAYER} is not your friend!` |
| `social.player.not.online` | `&c玩家 {PLAYER} 不在线！` | `&cPlayer {PLAYER} is not online!` |
| `social.player.not.exist` | `&c玩家 {PLAYER} 不存在！` | `&cPlayer {PLAYER} does not exist!` |
| `social.cannot.add.self` | `&c不能添加自己为好友！` | `&cYou cannot add yourself as a friend!` |
| `social.favorite.updated` | `&a已更新好友收藏状态！` | `&aFavorite status updated!` |
| `social.tp.disabled` | `&c传送到好友功能已禁用！` | `&cTeleport to friend feature is disabled!` |
| `social.tp.cooldown` | `&c传送冷却中！请等待 {SECONDS} 秒` | `&cTeleport on cooldown! Please wait {SECONDS} seconds` |
| `social.tp.success` | `&a已传送到 {PLAYER} 身边！` | `&aTeleported to {PLAYER}!` |
| `social.msg.only.friend` | `&c{PLAYER} 不是你的好友！只能向好友发送私聊消息` | `&c{PLAYER} is not your friend! You can only send private messages to friends` |
| `social.msg.prefix` | `&d[私聊]` | `&d[PM]` |
| `social.blocked` | `&c无法与 {PLAYER} 进行好友操作，因为存在黑名单关系` | `&cCannot perform friend operations with {PLAYER} due to blacklist` |
| `social.player.blocked` | `&c已将 {PLAYER} 加入黑名单` | `&cYou have blocked {PLAYER}` |
| `social.player.unblocked` | `&a已将 {PLAYER} 从黑名单移除` | `&aYou have unblocked {PLAYER}` |
| `social.already.blocked` | `&c{PLAYER} 已在黑名单中！` | `&c{PLAYER} is already on your blacklist!` |
| `social.not.in.blocklist` | `&c{PLAYER} 不在你的黑名单中！` | `&c{PLAYER} is not on your blacklist!` |
| `social.cannot.block.self` | `&c不能拉黑自己！` | `&cYou cannot block yourself!` |
| `social.auto.unfriend` | `&7（已自动解除好友关系）` | `&7(Friend relationship has been automatically removed)` |
| `social.gui.friend.list` | `&6好友列表 &7({COUNT}/{MAX})` | `&6Friend List &7({COUNT}/{MAX})` |
| `social.gui.blocklist.title` | `&4黑名单管理` | `&4Blacklist Management` |
| `social.gui.click.tp` | `&a左键点击: 传送到好友` | `&aLeft-click: Teleport to friend` |
| `social.gui.click.msg` | `&b右键点击: 发送私聊` | `&bRight-click: Send private message` |
| `social.gui.click.favorite` | `&eShift+左键: 收藏好友` | `&eShift+Left-click: Add to favorites` |
| `social.gui.click.unfavorite` | `&eShift+左键: 取消收藏` | `&eShift+Left-click: Remove from favorites` |
| `social.gui.click.remove.shift` | `&cShift+右键: 删除好友` | `&cShift+Right-click: Remove friend` |
| `social.gui.click.unblock` | `&a左键点击: 解除拉黑` | `&aLeft-click: Unblock player` |
| `social.help.title` | `&6=== 好友系统帮助 ===` | `&6=== Friend System Help ===` |
| `social.help.friend` | `&e/friend &f- 打开好友列表` | `&e/friend &f- Open friend list` |
| `social.help.list` | `&e/friend list &f- 列出所有好友` | `&e/friend list &f- List all friends` |
| `social.help.add` | `&e/friend add <玩家> &f- 发送好友请求` | `&e/friend add <player> &f- Send friend request` |
| `social.help.accept` | `&e/friend accept <玩家> &f- 接受好友请求` | `&e/friend accept <player> &f- Accept friend request` |
| `social.help.deny` | `&e/friend deny <玩家> &f- 拒绝好友请求` | `&e/friend deny <player> &f- Deny friend request` |
| `social.help.remove` | `&e/friend remove <玩家> &f- 删除好友` | `&e/friend remove <player> &f- Remove friend` |
| `social.help.tp` | `&e/friend tp <好友> &f- 传送到好友` | `&e/friend tp <friend> &f- Teleport to friend` |
| `social.help.msg` | `&e/friend msg <好友> <消息> &f- 私聊好友` | `&e/friend msg <friend> <message> &f- Private message friend` |
| `social.help.requests` | `&e/friend requests &f- 查看待处理请求` | `&e/friend requests &f- View pending requests` |
| `social.help.block.title` | `&6=== 黑名单功能 ===` | `&6=== Blacklist Features ===` |
| `social.help.block.command` | `&e/friend block <玩家> &f- 拉黑玩家` | `&e/friend block <player> &f- Block player` |
| `social.help.unblock` | `&e/friend unblock <玩家> &f- 解除拉黑` | `&e/friend unblock <player> &f- Unblock player` |
| `social.help.blocklist` | `&e/friend blocklist &f- 查看黑名单` | `&e/friend blocklist &f- View blacklist` |
| `social.command.description` | `好友系统` | `Friend system` |
| `social.list.empty` | `&e你还没有好友，使用 /friend add <玩家> 添加好友` | `&eYou have no friends yet. Use /friend add <player> to add one` |
| `social.list.header` | `&6=== 好友列表 ({COUNT}) ===` | `&6=== Friends ({COUNT}) ===` |
| `social.status.online` | `&a● 在线` | `&a● Online` |
| `social.status.offline` | `&7○ 离线` | `&7○ Offline` |
| `social.requests.empty` | `&e你没有待处理的好友请求` | `&eYou have no pending friend requests` |
| `social.requests.header` | `&6=== 好友请求 ===` | `&6=== Friend Requests ===` |
| `social.requests.entry` | `&e- &f{PLAYER} &7(点击接受: /friend accept {PLAYER})` | `&e- &f{PLAYER} &7(to accept: /friend accept {PLAYER})` |
| `social.friend.not.online` | `&c{PLAYER} 不在线！` | `&c{PLAYER} is not online!` |
| `social.msg.empty` | `&c请输入要发送的消息！用法: /friend msg <好友> <消息>` | `&cEnter a message to send! Usage: /friend msg <friend> <message>` |
| `social.msg.received` | `&f{SENDER} &7→ &f你: &r` | `&f{SENDER} &7→ &fyou: &r` |
| `social.msg.sent` | `&f你 &7→ &f{RECEIVER}: &r` | `&fyou &7→ &f{RECEIVER}: &r` |
| `social.msg.use.command` | `&e请使用命令发送私聊: &f/friend msg {PLAYER} <消息>` | `&eUse the command to send a private message: &f/friend msg {PLAYER} <message>` |
| `social.unblock.failed` | `&c解除拉黑失败！` | `&cCould not unblock that player!` |
| `social.gui.world` | `&7世界: &f{WORLD}` | `&7World: &f{WORLD}` |
| `social.gui.mode` | `&7模式: &f{MODE}` | `&7Mode: &f{MODE}` |
| `social.gui.added.time` | `&7添加时间: &f{TIME}` | `&7Added: &f{TIME}` |
| `social.gui.click.remove.offline` | `&c右键点击: 删除好友` | `&cRight-click: Remove friend` |
| `social.gamemode.survival` | `生存模式` | `Survival` |
| `social.gamemode.creative` | `创造模式` | `Creative` |
| `social.gamemode.adventure` | `冒险模式` | `Adventure` |
| `social.gamemode.spectator` | `旁观模式` | `Spectator` |
| `social.gui.prev.page` | `&a上一页` | `&aPrevious page` |
| `social.gui.next.page` | `&a下一页` | `&aNext page` |
| `social.gui.requests` | `&e待处理的好友请求 ({COUNT})` | `&ePending friend requests ({COUNT})` |
| `social.gui.click.view` | `&7点击查看` | `&7Click to view` |
| `social.gui.page` | `&e第 {PAGE} / {TOTAL} 页` | `&ePage {PAGE} / {TOTAL}` |
| `social.gui.blocked.time` | `&7拉黑时间: &f{TIME}` | `&7Blocked: &f{TIME}` |
| `social.gui.block.reason` | `&7原因: &f{REASON}` | `&7Reason: &f{REASON}` |
| `social.gui.unblock.hint` | `&7解除后可重新添加好友` | `&7Once unblocked, they can be added as a friend again` |
| `social.gui.back` | `&e返回好友列表` | `&eBack to friend list` |
| `social.gui.click.back` | `&7点击返回` | `&7Click to go back` |
| `social.gui.blocked.total` | `&7共 {COUNT} 人被拉黑` | `&7Blocked players: {COUNT}` |
| `social.gui.blocklist.empty.name` | `&a黑名单为空` | `&aYour blacklist is empty` |
| `social.gui.blocklist.empty.hint` | `&7你没有拉黑任何玩家` | `&7You have not blocked anyone` |
| `social.log.friend.update.failed` | `更新好友数据失败` | `Failed to update friend data` |
| `social.log.removed.key.check.failed` | `无法检查 {FILE} 中已移除的配置键；模块将跳过这项检查继续运行。` | `Could not check {FILE} for removed configuration keys; the module continues without that check.` |
| `social.log.config.default.save.failed` | `已按服务器语言写入 {FILE} 中的标题与消息，但保存失败` | `Could not save {FILE} after writing its title and messages in the server's language` |
| `social.removed.key.warning` | `{FILE} 仍包含 '{KEY}'，当前版本的 UltiSocial 已不再读取该键。{REASON} 从文件中删除该键即可消除此警告。` | `{FILE} still contains '{KEY}', which this version of UltiSocial no longer reads. {REASON} Delete the key from the file to silence this warning.` |
| `social.removed.key.reason.friend.join.world` | `这个旧键从未生效，现在仍不使用。要启用好友进入世界通知，请使用 notifications.friend_world_change.enabled（默认 false），冷却秒数由 notifications.friend_world_change.cooldown 设置。UltiKits/UltiSocial#21（UltiKits/UltiSocial#15）。` | `This old key never had any effect and remains unused. To opt into world arrival notifications, use notifications.friend_world_change.enabled (default false), with notifications.friend_world_change.cooldown in seconds. UltiKits/UltiSocial#21 (UltiKits/UltiSocial#15).` |
| `social.removed.key.reason.blacklist.message` | `从未有代码读取它：/friend block 与 /friend unblock 的回复来自本模块的语言文件（lang/en.yml、lang/zh.yml）；要自定义它们，请把该文件复制为以其语言代码加连字符开头的文件（例如 lang/zh-myserver.yml），在副本中修改回复，并在 plugins/UltiTools/config.yml 中设置 language: zh-myserver；直接修改官方文件的改动会在下次启动或模块重载时被恢复（UltiKits/UltiSocial#23）。` | `Nothing ever read it: the replies to /friend block and /friend unblock come from this module's language file (lang/en.yml, lang/zh.yml); to customise them, copy that file to one whose name starts with its language code and a hyphen (for example lang/en-myserver.yml), edit the replies there and set language: en-myserver in plugins/UltiTools/config.yml; an edit made in the official file itself is restored at the next start or module reload (UltiKits/UltiSocial#23).` |

The private-message templates now take `<prefix>` (the localized prefix) and `<message>` (the literal player message). Keep both in overrides of `social.msg.received` and `social.msg.sent`. The legacy `social.log.config.default.save.failed` entry is listed for reference only: the module no longer writes stock text back to disk and no longer emits that message.
