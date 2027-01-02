# Changelog

All notable changes to this project are documented in this file.
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

本文件记录本项目的所有重要更改，格式基于 [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)。

## [Unreleased]

### Added

- `/friend requests` and the requests button on the friend list open a page with the received requests. Select one to accept or deny it. The chat line about a new request ends with the time left and a `[View request]` button. The stock text of `social.request.received` no longer names the command, which is now in the button's hover text (`social.request.hint`). Nothing opens by itself, and closing the window leaves the request pending.
- Write a private message from a friend's profile. The form runs `/friend msg` as the player, so plugins that mute, filter or log that command also handle these messages.
- Add a friend from the friend list: select an online player or type a name. The page shows the result or the reason for a refusal.
- Block a player from the blocklist or from a friend's profile. A confirmation states the consequences first.

### Changed

- While a friend is offline, the Message button on their profile is grey and the reason is shown.
- `/friend requests` no longer lists the requests in chat.
- `/friend block` answers for a hidden player on their first visit as for a name that never joined, unless they are already a friend or blocked.
- Results of an action appear in a bar of their own. The title and counts stay in the header.
- Plain dialogs: the profile shows its buttons in two columns, and the last button of every dialog reads "Leave".
- Remove overrides for these 3 retired keys: `social.msg.use.command`, `social.requests.header`, `social.requests.entry`. `social.gui.message` is now the label of the button that opens the message form.
- English text says "blocklist" everywhere. Some lines said "blacklist". Message keys, settings and stored data keep their names.

### 中文

- `/friend requests` 和好友列表里的请求按钮会打开好友请求页，选择一条即可接受或拒绝。收到请求时，聊天消息末尾显示剩余时间和「查看请求」按钮。`social.request.received` 的默认文案不再写命令，命令改在按钮的悬停文字里（`social.request.hint`）。窗口不会自动弹出，关闭窗口后请求仍然有效。
- 可以在好友名片里直接写私聊。发送时以玩家身份执行 `/friend msg`，因此能禁言、过滤或记录这条命令的插件同样有效。好友离线时按钮变灰并说明原因。
- 好友列表可以添加好友：选择在线玩家或输入名字，页面显示结果或不能发送的原因。
- 黑名单页和好友名片可以拉黑玩家，确认页会先写明后果。
- `/friend requests` 不再在聊天栏列出请求。
- 对第一次进服且对您隐身的玩家执行 `/friend block`，回复与从未进过服的名字相同；已是好友或已被拉黑的除外。
- 操作结果单独显示在一条结果条里，页眉的标题和数量保留。
- 普通对话框：好友名片的按钮排成两列，每个对话框最后一个按钮统一为「离开」。
- 请删除以下 3 个已停用的翻译键的自定义项：`social.msg.use.command`、`social.requests.header`、`social.requests.entry`。`social.gui.message` 现在是打开私聊输入框的按钮文字。
- 英文界面统一使用 blocklist 一词，此前有几处写作 blacklist。消息键、配置项和已保存的数据名称不变。

## [5.1.0] - 2027-01-01

Requires UltiTools-API 7.15.0 or later. To upgrade from 5.0.0, stop the server, back up your settings and data, replace the UltiSocial JAR and restart the server. Your settings and saved data need no changes. For earlier versions, read the 5.0.0 section first.

Plain friend and blacklist dialogs now use white headings, details and button labels by default for better contrast. Your custom friend list title and message overrides are preserved. The panel colors stay the same.

### Custom translations

The 15 new `social.default.*` keys provide reference styles for shared messages. Plain dialogs apply white text only when a shared message matches its reference, including formatting. Keep your overrides on the original keys.

### 中文

需要 UltiTools-API 7.15.0 或更高版本。从 5.0.0 升级时，请停服、备份设置和数据、更换 UltiSocial JAR，再启动服务器。设置和已保存的数据无需改动。从更早版本升级请先阅读 5.0.0 一节。

好友和黑名单的普通对话框默认使用白色标题、详情和按钮文字，提高了文字对比度。自定义好友列表标题和自定义文案不会被覆盖，面板配色保持不变。

### 自定义翻译

新增的 15 个 `social.default.*` 键用作共用文案的样式参考。只有文案内容和格式都与参考值一致时，普通对话框才会将共用文案显示为白色。请继续使用原来的键自定义文案。

## [5.0.0] - 2026-12-31

Requires UltiTools-API 7.15.0 or later (`api-version: 71500`). Stop the server, back up settings and data, replace both the UltiTools and UltiSocial JARs, then start the server. From 4.0.4, keep your module settings and saved data. If you customized translations, update the overrides listed below. If you use an earlier version, including one before 4.0.0, first read the sections newer than your version in this order: [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#200---2026-10-21), [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#300---2026-12-07), [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#400---2026-12-24), [4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#402---2026-12-25), [4.0.3](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#403---2026-12-26).

### Friend and blocklist dialogs

- Dialogs replace the chest menus and their mouse shortcuts. If your client cannot display dialogs, use `/friend list` for a text list of friends. Viewing the blocklist requires dialog support.
- Each page shows up to eight players. Select a player to see available actions. **Removing a friend through the dialog requires a second confirmation.** Cancel comes first on the confirmation page.
- Panels show framed portraits and pixel stars. Use the page buttons to read long block reasons.

### Optional resource pack

Once someone opens a panel or a non-form dialog on the server, players may be offered the panel resource pack on subsequent joins. If they decline, they can still use plain dialogs. To disable panels, open `plugins/UltiTools/config.yml` and set `mode` under `dialog-panel` to `"off"`. Add the section if an older configuration lacks it, then run `/ul reload`.

### Custom translations

- Remove overrides for these 12 retired keys from 4.0.4: `social.gui.block.name`, `social.gui.blocked.total`, `social.gui.blocklist.empty.hint`, `social.gui.click.back`, `social.gui.click.favorite`, `social.gui.click.msg`, `social.gui.click.remove.offline`, `social.gui.click.remove.shift`, `social.gui.click.tp`, `social.gui.click.unblock`, `social.gui.click.unfavorite`, `social.gui.click.view`.
- New keys under `social.gui.` include `teleport`, `message`, `favorite.add`, `unfavorite`, `remove`, `unblock.action`, `cancel` and `return` for buttons, and `card` for player captions.
- New compact panel keys under the same prefix include `friends` and `blocks` for list titles, `pending` for the request count, `since` for the friendship date and `again` for the unblock hint. The keys `social.gui.back`, `social.status.online` and `social.status.offline` are unchanged.

### 中文升级说明

需要 UltiTools-API 7.15.0 或更高版本（`api-version: 71500`）。先停服并备份配置和数据，再替换 UltiTools 和 UltiSocial 两个 JAR，最后启动服务器。从 4.0.4 升级可保留模块设置和已保存的数据。若自定义过翻译，请按下文更新。从更早版本（包括 4.0.0 以前的版本）升级时，请先按顺序阅读以下比当前版本新的章节：[2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#200---2026-10-21)、[3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#300---2026-12-07)、[4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#400---2026-12-24)、[4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#402---2026-12-25)、[4.0.3](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#403---2026-12-26)。

### 好友和黑名单对话框

- 对话框取代了箱子菜单及其鼠标快捷操作。客户端无法显示对话框时，可用 `/friend list` 查看文字好友列表。查看黑名单需要客户端支持对话框。
- 每页最多显示 8 名玩家，选择玩家后可在详情页操作。**在对话框中删除好友需要再次确认。** 确认页将“取消”放在首位。
- 面板采用带相框的头像和像素星标。拉黑原因较长时，可用翻页按钮继续阅读。

### 可选材质包

服务器上首次有人打开面板或非表单对话框后，玩家再次进服时可能会收到加载面板材质包的询问。拒绝后仍可使用普通对话框。要关闭面板，请在 `plugins/UltiTools/config.yml` 中将 `dialog-panel` 下的 `mode` 设为 `"off"`。旧配置缺少这一节时请自行添加，改完执行 `/ul reload`。

### 自定义翻译

- 请删除以下 12 个已停用的 4.0.4 翻译键的自定义项：`social.gui.block.name`、`social.gui.blocked.total`、`social.gui.blocklist.empty.hint`、`social.gui.click.back`、`social.gui.click.favorite`、`social.gui.click.msg`、`social.gui.click.remove.offline`、`social.gui.click.remove.shift`、`social.gui.click.tp`、`social.gui.click.unblock`、`social.gui.click.unfavorite`、`social.gui.click.view`。
- `social.gui.` 下新增的按钮文字键包括 `teleport`、`message`、`favorite.add`、`unfavorite`、`remove`、`unblock.action`、`cancel` 和 `return`，玩家卡片文字用新增的 `card`。
- 同一前缀下新增的面板短文本键包括好友列表和黑名单标题 `friends`、`blocks`，申请数 `pending`，加好友日期 `since` 和解除拉黑提示 `again`。`social.gui.back`、`social.status.online` 和 `social.status.offline` 保持不变。

## [4.0.4] - 2026-12-26

Requires UltiTools-API 7.8.0 or later. To update from 4.0.3, replace the module JAR and restart the server.
When updating from an earlier version, first read each of these changelog sections that is newer than your
version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#400---2026-12-24)
4. [4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#402---2026-12-25)
5. [4.0.3](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#403---2026-12-26)

需要 UltiTools-API 7.8.0 或更高版本。从 4.0.3 升级时，替换模块 JAR 并重启服务器即可。
从更早的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#400---2026-12-24)
4. [4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#402---2026-12-25)
5. [4.0.3](https://github.com/UltiKits/UltiSocial/blob/v4.0.4/CHANGELOG.md#403---2026-12-26)

### Fixed

- A friend you have blocked can no longer teleport to you or send you messages, and you cannot teleport to them or send
  them messages either. It makes no difference which of the two friends blocked the other.
  - `/friend tp`, `/friend msg` and left-clicks and right-clicks in the friend menu give the `messages.blocked` reply,
    whether the friend is online or not.
  - The friend stays in `/friend list` and in the friend menu and is shown as offline, without world and game mode.
  - Neither of them gets the other's online and offline notices. Tab completion of `/friend tp` and `msg` leaves the
    friend out.
  - After unblocking, everything works between them again.
- To end such a friendship, use `/friend remove`, Shift+right-click in the friend menu, or `/friend block` once more:
  for a player who is already on your blacklist it now also ends a friendship that is still stored. No friendship is
  removed by the update itself.
- Nothing changes between friends without a block.
- 拉黑的好友不能再传送过来或发消息，你也不能传送到对方那里或给对方发消息。两人中无论是谁拉黑了对方，效果都一样。
  - `/friend tp`、`/friend msg` 以及好友菜单中的左键、右键点击，都回复 `messages.blocked` 这条提示，不论对方是否在线。
  - 这位好友仍留在 `/friend list` 和好友菜单里，显示为离线，不显示世界和游戏模式。
  - 双方都不会收到对方的上线、下线通知；`/friend tp`、`msg` 的 Tab 补全不列出这位好友。
  - 解除拉黑后，两人之间一切恢复正常。
- 想彻底解除这样的好友关系，可以用 `/friend remove`、在好友菜单中 Shift+右键点击，或再执行一次 `/friend block`：对方已在
  黑名单中时，这个命令现在会一并解除仍然保存着的好友关系。更新本身不会删除任何好友关系。
- 没有拉黑关系的好友之间，一切不变。

## [4.0.3] - 2026-12-26

Requires UltiTools-API 7.8.0 or later. To update from 4.0.2, replace the module JAR and restart the server.
When updating from an earlier version, first read each of these changelog sections that is newer than your
version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
4. [4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

需要 UltiTools-API 7.8.0 或更高版本。从 4.0.2 升级时，替换模块 JAR 并重启服务器即可。
从更早的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
4. [4.0.2](https://github.com/UltiKits/UltiSocial/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

### Fixed

- When another plugin hides a friend from a player, that friend is now offline for that player throughout this module.
  Until now only the world arrival notice took this into account.
  - `/friend list` and the friend menu show them as offline, without world and game mode. Their head in both menus
    is the one of an offline player.
  - `/friend tp`, `msg` and `add` and the clicks in the friend menu answer that the player is not online.
  - Tab completion of `/friend add` and `block` lists only players the sender can see. `/friend block` still works for
    every player.
  - The online and offline notices go only to friends who can see the player.

  Nothing changes for players who can see the friend, or when no plugin hides anyone.
- This applies to every plugin that hides players with the server's `hidePlayer` function: vanish plugins, and also
  plugins that let players hide others, for example in a lobby. Friends hidden that way are shown offline until they are
  shown again. If friends still get the online notice of a player who joins hidden, set the plugin that hides them to do
  so while they join, not afterwards.
- 其他插件对某位玩家隐藏了他的好友时，这位好友现在在本模块各处都按离线处理。此前只有进入世界通知会考虑这一点。
  - `/friend list` 和好友菜单显示为离线，不显示世界和游戏模式；两个菜单里的头像都与离线玩家相同。
  - `/friend tp`、`msg`、`add` 以及好友菜单中的点击，都回复对方不在线。
  - `/friend add`、`block` 的 Tab 补全只列出自己看得见的玩家；`/friend block` 对所有玩家仍然可用。
  - 上线、下线通知只发给看得见这位玩家的好友。

  看得见这位好友的玩家，以及没有插件隐藏任何人时，一切不变。
- 这适用于所有用服务器的 `hidePlayer` 功能隐藏玩家的插件：既包括隐身插件，也包括让玩家隐藏他人的插件（例如大厅里的
  「隐藏其他玩家」）。这样隐藏的好友会显示离线，重新显示后恢复。如果玩家隐身进服时好友仍收到上线通知，请把负责隐藏的插件
  设置为在进服时隐藏，而不是进服之后。

## [4.0.2] - 2026-12-25

Requires UltiTools-API 7.8.0 or later. To update from 4.0.0 or 4.0.1, replace the module JAR and restart the server.
When updating from a version before 4.0.0, first read each of these changelog sections that is newer than your
version, in this order:

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)

Players who changed their name before this update must join once more after it; only then are their stored names
updated.

If several servers share one database, joining any of them updates the stored name. On the other servers,
`/friend list`, tab completion and the menus can keep showing the old name until you rejoin, the renamed player joins
that server, or you use `/friend msg`, `tp`, `remove` or `unblock` (`unblock` refreshes the blacklist, the others the
friend list).

需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 或 4.0.1 升级时，替换模块 JAR 并重启服务器即可。
从 4.0.0 以前的版本升级时，请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)

更新前就改过名的玩家，要在更新后再进服一次，存储的名字才会更新。

多台服务器共用一个数据库时，改名的玩家进入其中任何一台，存储的名字就会更新。
在其他服务器上，`/friend list`、Tab 补全和菜单可能仍显示旧名字，直到您重新进服、改名的玩家进入那台服务器，或您用过 `/friend msg`、`tp`、`remove`、`unblock` 之一（`unblock` 刷新黑名单，其余刷新好友列表）。

### Fixed

- After a player changes their name and joins again, `/friend msg`, `tp`, `remove` and `unblock`, their tab completion
  and both menus use the new name, and the old name no longer refers to that player. Until now they only knew the name
  from the day the friendship or block was created.
  Friend requests that are still pending follow the new name too. Blocking an online player by their former name now
  stores their current name (UltiKits/UltiSocial#108).
- 玩家改名后再次进服时，`/friend msg`、`tp`、`remove`、`unblock` 及其 Tab 补全和两个菜单都改用新名字，旧名字不再指向这位玩家。
  此前它们只认建立好友关系或拉黑当天的名字。
  仍在等待处理的好友请求也会跟着使用新名字。
  用旧名字拉黑在线的改名玩家时，现在存入其当前名字（UltiKits/UltiSocial#108）。

## [4.0.1] - 2026-12-25

Requires UltiTools-API 7.8.0 or later. To update from 4.0.0, replace the module JAR and restart the server. When
updating from a version before 4.0.0, first read each of these changelog sections that is newer than your version,
in this order:

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#400---2026-12-24)

需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 升级时，替换模块 JAR 并重启服务器即可。从 4.0.0 以前的版本升级时，
请先按顺序阅读下列更新日志中比你当前版本新的各节：

1. [2.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#200---2026-10-21)
2. [3.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#300---2026-12-07)
3. [4.0.0](https://github.com/UltiKits/UltiSocial/blob/v4.0.1/CHANGELOG.md#400---2026-12-24)

### Fixed

- `/friend block` no longer makes the server wait when the name is not in its player cache. The name is looked up in
  the background and the reply follows. If you leave the server before the lookup finishes, nobody is blocked. Online
  and cached names are still blocked at once, now even if the cache entry has expired: a name that has passed to
  another account still means its former owner until the new owner joins (UltiKits/UltiSocial#105).
- 服务器的玩家缓存中没有某个名字时，`/friend block` 不再让服务器停下来等待查询。查询在后台进行，完成后再回复。如果您在查询
  完成前离开服务器，则不会拉黑任何人。在线玩家和已缓存的名字仍会立即拉黑，现在缓存条目过期后也是如此：
  名字转给别的账号后，在新主人进服之前仍指原主人（UltiKits/UltiSocial#105）。
- In the friend list, the glass pane shown when you have no pending requests no longer closes the menu when clicked. If
  the last request expires or is answered while the menu is open, clicking the requests button turns it into a pane
  (UltiKits/UltiSocial#106).
- 好友列表中，没有待处理请求时显示的玻璃板，点击后不再关闭菜单。如果最后一个请求在菜单打开期间过期或已处理，点击请求按钮会将其
  变为玻璃板（UltiKits/UltiSocial#106）。

### Documentation

- The README names the current key and file for customizing the friend world notice, and says that the notice and the
  stock texts in `config/social.yml` follow the recipient's language (UltiKits/UltiSocial#107).
- README 现在写明自定义好友进入世界通知所用的键和文件，并说明该通知和 `config/social.yml` 中的出厂文案按收件人的语言显示
  （UltiKits/UltiSocial#107）。

## [4.0.0] - 2026-12-24

### Changed

- UltiSocial now requires UltiTools-API 7.8.0 or later (`api-version: 780`). Older frameworks refuse to load
  it, so update UltiTools before replacing the module JAR.
- UltiSocial 现在需要 UltiTools-API 7.8.0 或更高版本（`api-version: 780`）。更早的框架会拒绝加载它，请先升级
  UltiTools，再替换模块 JAR。
- In the friend list, right-clicking an offline friend no longer removes them; it only says that they are offline.
  Shift+right-click removes a friend, online or offline. If you customized `social.gui.click.remove.offline`, change
  its text, because it still tells players that a right-click removes the friend.
- 在好友列表中右键点击离线好友不再删除好友，只提示对方不在线。删除好友统一使用 Shift+右键，不论对方是否在线。如果您自定义过
  `social.gui.click.remove.offline`，请修改文案，否则界面仍会告诉玩家右键可以删除好友。
- Blocking a player now cancels the pending friend requests between the two, and a request can no longer be accepted
  while either has blocked the other. 3.0.0 did not check blocks when a request was accepted. If the database cannot
  answer the check, accepting stops with an error in the console.
- 拉黑玩家现在会取消双方之间待处理的好友请求；任何一方拉黑了对方时，请求都不能再被接受。3.0.0 接受请求时不检查拉黑关系。
  数据库无法完成这项检查时，接受请求会中止，并在控制台报错。
- If SQLite or MySQL cannot check a stored block or friendship, teleporting from the friend menu or unblocking a player
  now stops with an error in the console. A failed check used to count as "no record", so a block could be missed.
- SQLite 或 MySQL 无法查询拉黑或好友记录时，从好友菜单传送、解除拉黑会中止，并在控制台报错。以前查询失败会当作「没有记录」，
  可能漏掉拉黑关系。
- When two friends or two blocked players share a stored name, `/friend remove`, `tp`, `msg` and `unblock` now change
  nothing and say that the name matches several players. 3.0.0 used the first match. Use the menus to pick the right
  one. The text can be customized as `social.name.ambiguous`.
- 两名好友或两名被拉黑的玩家保存的名字相同时，`/friend remove`、`tp`、`msg` 和 `unblock` 不再执行任何操作，并提示有多名玩家
  匹配。3.0.0 会对第一个匹配的玩家操作。请在菜单中选择正确的玩家。文案可通过 `social.name.ambiguous` 自定义。
- With SQLite storage, UltiTools-API 7.8.0 no longer syncs every commit to disk by default. A power loss or operating
  system crash can lose the last few friend or block changes; a server process crash does not. To sync every commit, set
  `sqlite.synchronous` to `FULL` in UltiTools' `config.yml` and restart.
- 使用 SQLite 存储时，UltiTools-API 7.8.0 默认不再对每次提交都强制落盘。断电或操作系统崩溃可能丢失最后几次好友或拉黑变更，
  仅服务器进程崩溃则不会。如需每次提交都落盘，请在 UltiTools 的 `config.yml` 中将 `sqlite.synchronous` 设为 `FULL` 并重启。

### Fixed

- The friend limit now also applies to the player who sent the request. In 3.0.0 several accepted requests could take
  them past it. The player accepting is told who is full (`social.sender.friends.full`) and can try again before the
  request expires.
- 好友上限现在也对发出请求的玩家生效。在 3.0.0 中，多个请求被接受后，发送方的好友数可能超过上限。接受方会看到是谁的好友已满
  （`social.sender.friends.full`），并可在请求过期前重试。
- Adding or removing a friend now changes both players' lists together or not at all. A failed write could leave only
  one of them seeing the other as a friend. Such one-sided records from before are not repaired.
- 添加或删除好友现在会同时更新双方的列表，要么都成功，要么都不变。以前写入失败可能导致只有一方仍把对方当作好友。
  以前留下的单方记录不会自动修复。
- An expired friend request no longer blocks a new one. Accepting a request can no longer fail with an internal error
  while expired requests are being cleaned up.
- 已过期的好友请求不再妨碍重新发送。清理过期请求时，接受请求也不再可能因内部错误而失败。
- A friend teleport that another plugin cancels no longer reports success or starts the cooldown.
- 好友传送被其他插件取消时，不再提示成功，也不再开始冷却。
- Changing a favorite no longer undoes a newer nickname, and changing a nickname no longer undoes a newer favorite.
- 修改收藏不再覆盖较新的备注，修改备注也不再覆盖较新的收藏。
- Unblocking removes every stored copy of the block. In 3.0.0 `/friend unblock` and the block list could report success
  while a duplicate record kept the player blocked.
- 解除拉黑现在会删除该拉黑关系的所有重复记录。在 3.0.0 中，`/friend unblock` 和黑名单菜单可能提示成功，但重复记录仍使玩家
  处于拉黑状态。
- In the menus, clicking a head acts on that player even if another one shares the name. The block list title shows the
  new count after unblocking, and a menu moves back a page when its last page becomes empty.
- 在菜单中点击头颅时，即使有同名玩家，也只对所点的玩家操作。解除拉黑后，黑名单标题会显示新的数量；最后一页变空时，菜单会退回
  上一页。

### Documentation

- The developer examples in the README use `getBeanRegistry()` instead of the deprecated `getContext()`.
- The README's storage tables now match the stored data. Pending friend requests are kept in memory only.
- The README's command and permission tables now show the permission the module really checks, `ultisocial.use`, which
  only operators have by default. The permission itself has not changed.
- README 的开发者示例改用 `getBeanRegistry()`，不再使用已弃用的 `getContext()`。
- README 的数据表说明已与实际存储一致；待处理的好友请求只保存在内存中。
- README 的命令表和权限表现在写的是模块实际检查的权限 `ultisocial.use`，默认只有 OP 拥有。权限本身没有变化。

## [3.0.0] - 2026-12-07

### Changed

- UltiSocial 3.0 requires UltiTools-API 7.1.0 (`api-version: 710`) on Paper 26.3 and Java 25.
- Friend and blacklist screens now use framework-managed Grid menus. While a menu is open, players
  can rearrange their own items below it. A double-click event never runs an icon action, and a second
  left-click on the same icon within 250 ms is ignored. Closing the menu before the next UI tick
  discards the queued action (for example, the friend is not removed and no confirmation is sent).
  Layout, button purposes and left/right/Shift actions are unchanged. Pending requests still close
  the menu before the command runs on the following tick.
- Built-in English and Chinese messages use Adventure MiniMessage. Old `lang/` customizations are not
  imported: use the [key table](docs/migration-6x-to-7x.md) to copy them to the corresponding
  `plugins/UltiTools/pluginConfig/UltiSocial/messages/<locale>.yml` override, update the tags and
  placeholders, and run `/ul reload UltiSocial`. Custom `config/social.yml` text still accepts `&` codes.
- Stock 6.x title and message values in `config/social.yml` are recognized in both languages and
  rendered in the receiving player's language. UltiSocial doesn't rewrite those values on startup or
  reload. Operator-authored values keep their legacy `&` colors and `{PLAYER}`, `{COUNT}`, `{MAX}` placeholders.
- Back up module data before upgrading. Item data written by the 7.x framework cannot be read by 6.x;
  restore the matching backup if rolling back.

### Added

- Opt-in friend world-arrival notices. With `notifications.friend_world_change.enabled: true` in
  `config/social.yml` (default `false`), friends already in the destination world are told when a
  player switches worlds. `notifications.friend_world_change.cooldown` (0–3600 seconds, default 30)
  throttles the notices per arriving player. Blocks in either direction suppress the notice, and an
  explicit deny of `ultisocial.notify.world` opts a player out of receiving and announcing
  (UltiKits/UltiSocial#21).
- 新增可选的好友进入世界通知。在 `config/social.yml` 中设置 `notifications.friend_world_change.enabled: true`
  （默认 `false`）后，玩家切换世界时，已在目标世界的好友会收到通知。`notifications.friend_world_change.cooldown`
  （0–3600 秒，默认 30）按到达玩家限流。任一方向的黑名单都会屏蔽通知；显式拒绝 `ultisocial.notify.world`
  可让玩家既不接收也不公告（UltiKits/UltiSocial#21）。

### Fixed

- Queued friend-list removals now read the current friendship by UUID and silently skip a pair
  already removed by an earlier click. Both shift+right-click and offline right-click avoid an
  extra "is not your friend" reply; the explicit `/friend remove` command keeps that reply.
- A queued friend teleport now resolves the target again and refuses a disconnected target without
  moving the viewer, reporting success or consuming cooldown, for both teleport backends.
- Friend-list teleports now check the current stored friendship and both blacklist directions when
  the queued action runs, rather than trusting the open menu or cached lists. The check is pair-scoped
  (UltiKits/UltiSocial#32).
- A refused friend-list teleport (the friend went offline, or the friendship was removed or blocked
  meanwhile) now closes the friend list instead of leaving the outdated list on screen, and drops both
  players' cached friend and block lists so the next `/friend list` shows the stored state
  (UltiKits/UltiSocial#53).
- Removing a friend now deletes every stored row of that pair. Older data could hold two rows for one
  friend; the second one kept the friendship alive after a removal (UltiKits/UltiSocial#53).
- 好友列表中被拒绝的传送（好友已下线，或期间好友关系被删除或拉黑）现在会关闭好友列表，不再把过时的列表留在屏幕上，
  并清除双方缓存的好友与黑名单列表，下次 `/friend list` 显示存储中的实际状态（UltiKits/UltiSocial#53）。
- 删除好友时现在会删除该好友对的所有存储行。旧数据中一个好友可能存有两行，删除后另一行会让好友关系继续存在
  （UltiKits/UltiSocial#53）。

### Known limitations

- Timing for a friendship removal or block on another Paper server sharing the same MySQL database
  has not been verified on live servers. Do not rely on cross-server revocation to cancel an already
  queued friend-list teleport atomically.
- 两台 Paper 共用 MySQL 时的撤销时序尚未真机验证；不要依赖另一台服务器的删除好友或拉黑操作原子地取消已排队的好友传送。

## [2.0.0] - 2026-10-21

### Added

- A warning for a setting this version no longer reads. If `notifications.friend_join_world` (removed,
  see `### Removed`) is still in your `config/social.yml`, which it will be on any server that has run
  an earlier version, the module logs one warning when it is enabled and on every reload of it
  (`/ul reload` or `/ul reload UltiSocial`), naming the module, the file and the key and saying that
  nothing replaces it. Deleting the key from the file silences the warning; leaving it there changes
  nothing else (UltiKits/UltiSocial#15).
- 新增对本版本已不再读取的设置项的警告。若已移除的 `notifications.friend_join_world`（见 `### Removed`）仍保留在
  你的 `config/social.yml` 中（运行过旧版本的服务器都会如此），本模块会在启用时以及每次重载本模块时
  （`/ul reload` 或 `/ul reload UltiSocial`）输出一条警告，指明模块、文件和键，并说明没有其他设置取代它。
  从文件中删除该键即可消除警告；保留它不会产生其他任何影响（UltiKits/UltiSocial#15）。

### Changed

- This version requires UltiTools 6.3.0 or later and declares `api-version: 630` in `plugin.yml`,
  up from `620` in the last release, 1.0.0. A framework older than 6.3.0 refuses it at
  load with a warning containing `UltiSocial load failed` and `UltiTools version is outdated`, and the
  module's own start-up does not run; depending on the framework version, an error stack trace may be
  logged before that warning (UltiKits/UltiTools-Reborn#544).
  Upgrade UltiTools to 6.3.0 before replacing this module's JAR.
- 本版本需要 UltiTools 6.3.0 或更高版本，并在 `plugin.yml` 中声明 `api-version: 630`，上一个发布版本 1.0.0
  声明的是 `620`。6.3.0 之前的框架会在加载时拒绝本模块，警告中含 `UltiSocial load failed` 与
  `UltiTools version is outdated`，模块自身的启动逻辑不会运行；视框架版本而定，该警告之前可能先出现一段错误堆栈
  （UltiKits/UltiTools-Reborn#544）。更换模块 JAR 前请先将 UltiTools 升级到 6.3.0。

- `plugin.yml` now declares `identify-string: ultisocial`, the key of this module's entry in the
  UltiCloud catalogue. The framework's update check and `/upm update` skip a module that does not
  declare it, so this module now takes part in both: a later published version carrying the same key
  is reported at startup and can be installed with `/upm update` (UltiKits/UltiTools-Reborn#474).
- `plugin.yml` 现在声明 `identify-string: ultisocial`，即本模块在 UltiCloud 模块目录中的条目键。框架的更新检查和
  `/upm update` 会跳过未声明该键的模块，因此本模块现在会参与两者：带有同一键的更高发布版本会在启动时提示，
  并可用 `/upm update` 安装（UltiKits/UltiTools-Reborn#474）。

- Message and title settings in `config/social.yml` — the friend-list title (`gui_title`) and
  the ten messages (`messages.friend_added`, `friend_removed`, `friend_online`, `friend_offline`,
  `request_sent`, `request_received`, `request_denied`, `max_friends_reached`, `already_friends`,
  `blocked`) — are written in the server's language when the module starts, and the file is what the
  module shows (for example `messages.friend_added` holds `&aYou and {PLAYER} are now friends!` under
  `language: en`); previously they were fixed Chinese text, so `language: en` had no effect on them
  (UltiKits/UltiSocial#14). A setting that is still built-in text — in any language, or a default an
  earlier version shipped — follows `language`: it is rewritten when the module starts or after
  `/ul reload`. A setting you edited is kept. To keep a built-in text but stop it following
  `language`, change at least one character. The text written is this module's built-in text: edit
  these settings in `config/social.yml`; an edit of the extracted language file does not change them
  (earlier versions never read them from the language file either).
- `config/social.yml` 中的消息与标题设置——好友列表标题（`gui_title`）与十条消息（`messages.friend_added`、
  `friend_removed`、`friend_online`、`friend_offline`、`request_sent`、`request_received`、`request_denied`、
  `max_friends_reached`、`already_friends`、`blocked`）——在模块启动时按服务器语言写入，文件内容即模块显示的内容；
  此前它们是写死的中文，`language: en` 对它们不起作用（UltiKits/UltiSocial#14）。仍为内置文本（任一语言的内置文本，
  或旧版本的出厂默认值）的设置会跟随 `language`：模块启动或执行 `/ul reload` 后改写为当前语言的文本。你改过的设置
  保持不变。若想保留内置文本又不让它跟随语言，请至少改动一个字符。写入的是本模块的内置文本：请在 `config/social.yml`
  中修改这些设置；修改已解压的语言文件不会改变它们（旧版本同样从不从语言文件读取它们）。

### Fixed

- Toggling a friend's favorite star (shift+left-click in `/friend`) for a friendship whose stored row is
  gone, for example because another server sharing the same database removed it, is now logged as
  `Failed to update friend data` on every storage type. Before, the write did nothing and nothing was
  logged, except on JSON storage, where it failed with a raw error. The same applies to
  `FriendService#setNickname`, which no command or menu of this module calls. A write that fails in the
  storage layer is now logged by the module with its cause and the click carries on (the menu refreshes and
  says `Favorite status updated!`), where before the failure aborted the click with an error in the
  console. The cached friend list is dropped in both cases, so the next view reads the stored rows
  (UltiKits/UltiSocial#29).
- 当某个好友关系在存储中的记录已不存在（例如共用同一数据库的另一个服务器已将其删除）时，切换好友收藏星标
  （在 `/friend` 中 Shift+左键）现在在所有存储类型下都会记录 `Failed to update friend data`。此前这次写入什么也没做
  且没有任何日志（JSON 存储则以原始错误失败）。`FriendService#setNickname`（本模块没有命令或菜单调用它）同样如此。
  存储层写入失败时，模块现在会连同原因一起记录日志，点击继续进行（菜单刷新并提示 `Favorite status updated!`），
  此前该失败会使点击以控制台错误中止。两种情况下缓存的好友列表都会被丢弃，下次查看会重新读取存储中的记录
  （UltiKits/UltiSocial#29）。

- The pending-requests button in the friend list (`/friend`, slot 47) now closes the menu and runs
  `/friend requests` on the next server tick instead of inside the click event, where Paper forbids
  changing the player's view and where the framework now runs a command at the moment it is dispatched.
  What the player sees is unchanged: the menu closes and the list of requests appears in chat
  (UltiKits/UltiSocial#27). The same holds for every other click in the friend list that closes it
  (teleport to a friend, the private-message hint, removing a friend) and for the block list's Back button,
  which closes the block list and opens the friend list: the close or open, and what follows it, now happen
  on the next tick in one task instead of inside the click event, and the teleport cooldown is checked again when
  that task runs, so two clicks in one tick still teleport once (UltiKits/UltiSocial#30).
- 好友列表（`/friend`）中的待处理请求按钮（第 47 格）现在会在下一个服务器 tick 关闭菜单并执行
  `/friend requests`，而不是在点击事件内执行；Paper 不允许在点击事件中改变玩家视图，框架现在也会在命令被派发的
  那一刻执行命令。玩家看到的效果不变：菜单关闭，请求列表显示在聊天栏中（UltiKits/UltiSocial#27）。好友列表中其他会
  关闭菜单的点击（传送到好友、私聊提示、删除好友）以及黑名单界面的「返回」按钮（关闭黑名单并打开好友列表）同样如此：
  关闭或打开界面以及随后的操作，现在都在下一个 tick 的同一个任务中完成，而不是在点击事件内；传送冷却在该任务运行时会再次检查，
  因此同一 tick 内的两次点击仍只传送一次（UltiKits/UltiSocial#30）。

- The warning about a key this version no longer reads now prints the configuration file's path exactly
  as it is. A path containing `{KEY}` or `{REASON}` was rewritten by the placeholders filled after it.
- 关于本版本已不再读取的配置键的警告，现在会原样打印配置文件路径。此前路径中若含有 `{KEY}` 或 `{REASON}`，
  会被随后填入的占位符改写。

- The README's configuration example now names the real file, `config/social.yml`, with its real keys
  (`max_friends`, `request_timeout`, `notifications.*`, `tp_to_friend.*`, `gui_title`, `messages.*`)
  and defaults (`tp_to_friend.cooldown` is 30). It named `config/social_config.yml` and Java field
  names that nothing reads (UltiKits/UltiSocial#22).
- README 中的配置示例现在写明实际的文件 `config/social.yml`、实际的键名（`max_friends`、`request_timeout`、`notifications.*`、
  `tp_to_friend.*`、`gui_title`、`messages.*`）与默认值（`tp_to_friend.cooldown` 为 30）。此前它写的是
  `config/social_config.yml` 和任何代码都不读取的 Java 字段名（UltiKits/UltiSocial#22）。

- Blocking a friend with `/friend block <player>` now also says that the friendship was removed
  ("(Friend relationship has been automatically removed)"), for an online or an offline player. The
  command asked whether the two were friends only after the block had already removed the friendship,
  so the line never sent (UltiKits/UltiSocial#17).
- 用 `/friend block <玩家>` 拉黑好友时，现在会另外提示好友关系已被自动解除（对在线和离线玩家都有效）。此前命令在拉黑已经
  解除好友关系之后才判断两人是否为好友，所以这行提示从不发送（UltiKits/UltiSocial#17）。

- `language: en` now applies to everything this module shows or logs: every `/friend` reply and the
  help, both GUIs (titles, lore, game-mode names, click tips, buttons), the replies to GUI clicks, the
  command description, and the console lines. Most of this was fixed Chinese text in every language,
  although the language files already held English text for it that no code read; the console lines
  were fixed English text and now follow `language: zh` too (UltiKits/UltiSocial#14). A private
  message's own words are shown exactly as typed. The enable line now reads
  `UltiSocial has been enabled!`; it used to name a version, v1.1.0, that this module never had.
- `language: en` 现在对本模块显示或记录的全部内容生效：`/friend` 的所有回复与帮助、两个界面（标题、说明、游戏模式名称、
  点击提示、按钮）、界面点击的回复、命令描述以及控制台日志。其中大部分原先在任何语言下都是写死的中文，而语言文件中其实已有
  无人读取的英文文本；控制台日志原先写死为英文，现在也跟随 `language: zh`（UltiKits/UltiSocial#14）。私聊消息本身按原样显示。
  启用日志现为 `UltiSocial has been enabled!`，此前其中写的版本号 v1.1.0 本模块从未有过。

- Reloading this module (`/ul reload UltiSocial`, or `/ul reload` for every module) now re-reads
  `config/social.yml` and rebuilds the catalogue for the language in use, checking its official
  language file rather than every shipped language, so an edited value such as
  `tp_to_friend.enabled` applies to the next command without a restart. The framework's reload
  already performed both steps, but this module's reload method replaced it and only logged a line,
  so neither step ran and the reload reported success without reloading anything. UltiTools 6.3.0
  also runs its `@ConditionalOnConfig` drift check at this point (this module has no conditional
  beans, so it reports nothing) and logs its own per-module reload line (UltiKits/UltiSocial#13).
- After `/upm uninstall UltiSocial`, the module's `/friend` command (with its `/friends` and `/f`
  aliases) is now really removed and its listeners (friend online/offline notifications and the
  friend-list and block-list GUI clicks) stop firing; this module has no unload work of its own.
  Previously both stayed active until the server restarted (UltiKits/UltiSocial#13).
- 重载本模块（`/ul reload UltiSocial`，或对所有模块执行 `/ul reload`）现在会重新读取 `config/social.yml`
  并重建当前使用语言的词典、检查其官方语言文件，而非所有随模块发布的语言；修改后的 `tp_to_friend.enabled` 等配置无需重启即可对下一条命令生效。框架的重载本已执行这两步，
  但本模块的重载方法替换了它且只输出一行日志，因此这两步都不会执行，重载报告成功却什么也没有重载。
  UltiTools 6.3.0 还会在此时执行 `@ConditionalOnConfig` 漂移检查（本模块没有条件注册的 Bean，因此不会报告任何
  内容）并输出框架自身的模块重载日志（UltiKits/UltiSocial#13）。
- 执行 `/upm uninstall UltiSocial` 后，本模块的 `/friend` 命令（及其 `/friends`、`/f` 别名）现在会被真正移除，
  其监听器（好友上线/下线通知，以及好友列表与黑名单界面的点击）也不再触发；本模块自身没有卸载工作。
  此前两者都会一直生效到服务器重启（UltiKits/UltiSocial#13）。

### Removed

- `messages.player_blocked` and `messages.player_unblocked` never took effect and have been removed;
  they can be deleted from existing `config/social.yml` files. Nothing ever read them: `/friend block`
  and `/friend unblock` replied with fixed text, and now reply from the language file (`lang/en.yml`,
  `lang/zh.yml`); to customise them, copy the official language file to one whose name starts with its
  language code and a hyphen (for example `lang/en-myserver.yml`), edit the replies there and set
  `language: en-myserver` in `plugins/UltiTools/config.yml` (an edit made in the official file itself is
  restored at the next start or module reload, UltiKits/UltiTools-Reborn#616). A file that still holds either key gets
  the same warning as `notifications.friend_join_world`, at start-up and on every reload of the
  module (UltiKits/UltiSocial#23).
- `messages.player_blocked` 与 `messages.player_unblocked` 从未生效，现已移除，可从现有的 `config/social.yml` 中删除。
  从未有代码读取它们：`/friend block` 与 `/friend unblock` 的回复原为写死的文本，现在来自语言文件（`lang/en.yml`、
  `lang/zh.yml`）；要自定义这两条回复，请把官方语言文件复制为以其语言代码加连字符开头的文件（例如 `lang/zh-myserver.yml`），
  在副本中修改，并在 `plugins/UltiTools/config.yml` 中设置 `language: zh-myserver`（直接修改官方文件的改动会在下次启动或模块重载时被恢复，
  UltiKits/UltiTools-Reborn#616）。仍含其中任一键的文件，会在启动时以及每次重载本模块时收到与
  `notifications.friend_join_world` 相同的警告（UltiKits/UltiSocial#23）。

- The module's own console lines `UltiSocial has been disabled!` (on unload) and
  `UltiSocial configuration reloaded!` (on `/ul reload UltiSocial` or `/ul reload`). Both were
  English literals, not language keys; the never-consulted `social_disabled` language key, which
  described the unload line, is removed from both language files. UltiTools 6.3.0 logs one reload
  line per module (`Module 'UltiSocial' reloaded.`) (UltiKits/UltiSocial#13).
- 移除本模块自身的控制台行 `UltiSocial has been disabled!`（卸载时）和 `UltiSocial configuration reloaded!`
  （`/ul reload UltiSocial` 或 `/ul reload` 时）。两者均为英文字面量而非语言键；同时从两个语言文件中移除描述
  卸载行但从未被使用的 `social_disabled` 语言键。UltiTools 6.3.0 会为每个模块输出一行重载日志
  （`Module 'UltiSocial' reloaded.`）（UltiKits/UltiSocial#13）。
- The `notifications.friend_join_world` setting in `config/social.yml` (default `false`, described
  as "Notify when friend joins your world"). It never had any effect in any version: nothing read
  it, and this module has no notification for a friend entering your world at all, so switching it
  on or off never changed anything a player saw. The notification is recorded as a feature request,
  UltiKits/UltiSocial#21 — removing the setting does not reject the feature. A server upgraded from
  an earlier version keeps the key in its `social.yml`, because the framework never deletes a key
  from an operator's file; the key can simply be deleted, and leaving it there changes nothing
  players see (UltiKits/UltiSocial#15).
- 移除 `config/social.yml` 中的 `notifications.friend_join_world` 设置项（默认 `false`，说明为"好友进入你所在
  世界时通知"）。它在任何版本中都从未生效：没有任何代码读取它，本模块也根本没有"好友进入你所在世界"的通知，
  因此开启或关闭它从未改变玩家看到的任何内容。该通知已作为功能请求记录在 UltiKits/UltiSocial#21——删除设置
  并不代表否决该功能。从旧版本升级的服务器，其 `social.yml` 中仍会保留该键，因为框架从不删除运维文件中的键；
  直接删除该键即可，保留它也不会改变玩家看到的任何内容（UltiKits/UltiSocial#15）。
