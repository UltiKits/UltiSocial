# UltiSocial — Feature Inventory

This document catalogues every operator- or player-visible function, command, content item and
configuration key in this repository, as read directly from source. It is an internal reference
for UAT execution and issue reconciliation — the public description of these features lives on
<https://doc.ultikits.com/>. Update this file in the same pull request as any feature change.

## Conventions

- **ID grammar:** `<repo-slug>.<area>.<action>`, dot-separated, every segment lowercase ASCII
  drawn from `[a-z0-9-]`. `<repo-slug>` is the repository name lowercased with no separators —
  `ultisocial` here, `ultichat`, `ultitools`, `ultitools-example` for
  `UltiTools-External-Example`. `<area>` is the feature section's slug. `<action>` is the verb.
  A `config` row is the one shape that exceeds three segments and is exempt from the
  lowercase-ASCII rule for its key-path suffix:
  `<repo-slug>.config.<file-stem>.<yml key path>`, the key path keeping its own dots and its own
  casing verbatim from the yml file. An ID changes only when the feature's identity changes,
  never on rewording. IDs are unique within a repository.
- **Kind**, exactly these eight values: `command`, `config`, `event`, `gui`, `scheduled`,
  `placeholder`, `persistence`, `gate`. Each maps one-to-one onto a reconciliation-table line.
  This module has no `placeholder` rows (no PlaceholderAPI usage anywhere in source) and no
  `gate` rows (its `@ConditionalOnConfig` count is 0) — both Kinds stay in the vocabulary for
  cross-repository consistency even though neither appears below.
- **Tier**, exactly three: `player`, `admin`, `internal`. Judged from what the feature is for.
  This module is the ecosystem's clearest `player`-tier surface: friend requests, blocks, and the
  lists themselves are things any player uses directly on themselves — there is no admin-facing
  command anywhere in `FriendCommand` (no `requireOp`, no cross-player admin variant the way
  UltiBackup's `/backup admin ...` has one). Every `command` row below is `player` tier.
- **Manual**, exactly three: `detailed`, `brief`, `none`.
- **Target**, exactly four: `player`, `console`, `both`, or `n/a`. `FriendCommand`'s class-level
  `@CmdTarget(CmdTargetType.PLAYER)` makes every one of its 14 `@CmdMapping` sites `player` —
  there is no console-usable command in this module.
- **Permission:** the literal node string, `none`, or `n/a`. `FriendCommand` declares one
  class-level permission (`ultisocial.use`) with no `requireOp` and no per-`@CmdMapping`
  override (grep confirms zero uses of `@CmdMapping(permission=)` in this class), so every
  command row below reads `ultisocial.use` with no suffix.
- **Source:** `ClassName#member` — the class and member that actually reads or applies the
  feature — for every Kind, `config` included: all 19 `config` rows below cite the reading member,
  not `SocialConfig`'s own field declaration.
- **Row order:** by section, then by ID ascending within the section.
- **No manual prose:** no troubleshooting column, no explanatory paragraphs, no draft page text.
  A hazard noticed while reading becomes a negative checklist row, not a note here. Where a
  feature's actual runtime behaviour genuinely diverges from what its own shipped language
  catalogue implies it does (a dead lang key, a config key with no reader), that fact is stated
  here as a plain, sourced observation, with the filed issue number.

### Language

Built-in player messages, GUI text and command descriptions use the framework's message catalogue
(`messages/en.yml`, `messages/zh.yml`) in the receiving player's language. Console text uses the
framework's `fallback-language`. An exact historical stock title or message value in
`config/social.yml` follows the same recipient-language rules without rewriting the file. A custom
value stays literal and continues to support the legacy color codes and placeholders.

### Reconciliation command family

The canonical form for counting an annotation site across this repository's real sources:

```bash
find <repo-root> -path '*/src/main/java/*' -name '*.java' -not -path '*/target/*' \
  -not -path '*/.worktrees/*' -print0 | xargs -0 grep -nE '^[[:space:]]*@AnnotationName\b' | wc -l
```

This form defeats three measured traps, each of which produces a wrong-but-plausible number
rather than an error: multi-root repositories (UltiBot), git worktrees/build output
(UltiEconomy's `.worktrees/economy-v2/`), and javadoc/string-literal mentions of an annotation
name (defeated by the `^[[:space:]]*@` line-start anchor). None of the three traps applies to
this single-root, worktree-free module, but the robust `find` form is used regardless — the same
command must work unmodified across all 18 repositories.

**GUI page classes** are found in the module’s `gui` package. `SocialMenus` builds both component pages with `UiService`:

```bash
find <repo-root>/src/main/java -path '*/gui/*' -name '*.java' -not -path '*/target/*' | wc -l
```

**Positive control:** the line-start form returns `@CmdExecutor` = 1, `@CmdMapping` = 14,
`@EventListener` = 1 (class), `@EventHandler` = 5 (handler methods), `@Scheduled` = 1,
`@ConditionalOnConfig` = 0, `@ConfigEntity` = 1, `@ConfigEntry` = 19, `@Table` = 2 — confirmed by
reading `FriendCommand.java` (14 mappings) and `SocialConfig.java` (19 entries: the previous
17 plus two opt-in world-notification settings added for `UltiKits/UltiSocial#21`). The historical
`notifications.friend_join_world` and two unread blacklist-message keys remain removed. The
`find`-based GUI-source count above returns 1: `SocialMenus.java`, included in the coverage gate and covered by the GUI UAT rows.
This document has 13 command rows for 14 `@CmdMapping` sites: `ultisocial.friend.requests` covers
`requests` and `requests <player>`.

**Reconciliation note — event Kind:** `SocialListener` has five `@EventHandler` methods: `updateNamesOnJoin` and `onPlayerJoin` for a join, `onPlayerQuit` and `clearCacheOnQuit` for a quit, and `onPlayerChangedWorld`. The two quit methods share the `friend-offline-notify` row. The dialog page dispatches actions to `SocialMenus`.
The three lifecycle rows (`reload`, `removed-key-warning`, `legacy-text-defaults`) have no Bukkit
handler: module enable and reload drive them. There are seven `event` rows in total.

## Friend Management Commands

`FriendCommand` — class-level `@CmdExecutor(alias = {"friend", "friends", "f"}, permission =
"ultisocial.use", description = "social.command.description")` — a language key the framework translates
("Friend system" under `language: en`) — and a player-only sender validator.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.friend.accept | Accept a pending friend request by the sender's name, atomically creating a bidirectional friendship (one `FriendshipData` row for each side). Acceptance fails if either player is at `max_friends`. The receiver’s own limit message takes priority when both lists are full. The message names the sender only when the receiver has room and the sender is full. Its outcome messages come from the language file, the friend-added one through `messages.friend_added` (stock text follows the recipient's language; configured overrides are preserved) | command | `/friend accept <player>` | ultisocial.use | player | player | brief | FriendCommand#acceptRequest, FriendService#acceptRequest |
| ultisocial.friend.add | Send a friend request to an online player; ignores expired requests in both directions and attempts auto-acceptance for a live reverse request, returning the acceptance result. Every reply follows `language`: the not-online and self-add refusals and the already-sent refusal come from the language file, and the blocked, already-friends, max-friends, sent and received messages through their `messages.*` settings (stock text follows the recipient's language; configured overrides are preserved) | command | `/friend add <player>` | ultisocial.use | player | player | brief | FriendCommand#addFriend, FriendService#sendRequest |
| ultisocial.friend.blocklist | Open the blocklist management GUI (`ultisocial.gui.block-list`) for the sender's own blocklist | command | `/friend blocklist` | ultisocial.use | player | player | brief | FriendCommand#openBlockList |
| ultisocial.friend.block | Add a player (online or a known offline player) to the sender's blacklist. Online names and names in the server's profile cache are handled at once, even if the cache entry has expired: a name that has since passed to another account still means its former owner until the new owner joins under it. Any other name is looked up off the server thread, then checked and stored back on it; if the sender leaves before that, nothing is stored. When the name typed is the former name of a player who is online under a new one, the new name is stored; the reply still shows the name as typed. A player who is hidden from the sender is blocked like an offline one: same replies, and the name is stored as typed. On their first visit, a hidden player who is neither a friend nor already blocked gets the `player_not_exist` reply, like a name that never joined. A successful block cancels pending requests between the pair in both directions on this server. Explicit and reciprocal acceptance check stored blocks in both directions and discard blocked requests. Blocking automatically removes any existing friendship with that player (both directions), and then says so with a second line (`auto_unfriend`), for an online or an offline target (fixed, `UltiKits/UltiSocial#17`: the friendship is read before the block removes it). For a player already on the blacklist the reply is `already_blocked` and no row is added; if a friendship between the two is still stored, in one or both directions, it is removed and the `auto_unfriend` line follows. Its replies come from the language file (`player_blocked`, `already_blocked`, `cannot_block_self`, `player_not_exist`, `auto_unfriend`); the configuration key `messages.player_blocked`, which nothing ever read, is removed (`UltiKits/UltiSocial#23`) | command | `/friend block <player>` | ultisocial.use | player | player | brief | FriendCommand#blockPlayer, FriendService#addToBlacklist |
| ultisocial.friend.deny | Deny a pending friend request by the sender's name, removing it from the pending queue without creating a friendship. Outcome messages come from the language file (`no_pending_request`, `request_not_exist`) or `messages.request_denied` (stock text follows the recipient's language; configured overrides are preserved) | command | `/friend deny <player>` | ultisocial.use | player | player | brief | FriendCommand#denyRequest, FriendService#denyRequest |
| ultisocial.friend.help | Print the `/friend` command usage summary, including the blocklist sub-section; fourteen lines from the language file (`help_title` through `help_blocklist`) | command | `/friend help` | ultisocial.use | player | player | none | FriendCommand#help |
| ultisocial.friend.list | List the sender's own friends, sorted favorites-first then alphabetically, each with an online/offline indicator (offline while there is a block in either direction); every line comes from the language file | command | `/friend list` | ultisocial.use | player | player | brief | FriendCommand#listFriends, FriendService#findOnlineFriend |
| ultisocial.friend.msg | Send a private message to an online friend; refuses a non-friend target, a friend with a block in either direction, an offline target, or an effectively-empty message (whitespace-only after trimming), checked in this order. The block refusal is `messages.blocked`; every other refusal and the private-message prefix (`[PM]` under `language: en`) come from the language file; the message itself is shown exactly as typed, without control characters and section signs. The Message form of the friend profile takes up to 228 characters and runs this command as if the player had typed it, so a plugin that cancels, changes or logs the command does the same to the form | command | `/friend msg <player> <message...>` | ultisocial.use | player | player | brief | FriendCommand#sendMessage, FriendService#sendPrivateMessage |
| ultisocial.friend.open | Open the paginated friend list GUI (`ultisocial.gui.friend-list`) for the sender's own friends; this is the module's default (bare-argument) command | command | `/friend` (bare, no arguments) | ultisocial.use | player | player | brief | FriendCommand#openFriendList |
| ultisocial.friend.remove | Remove an existing friendship, atomically removing BOTH sides' `FriendshipData` rows (all stored rows for the pair, including duplicates). Outcome messages come from the language file (`not_friend`) or `messages.friend_removed` (stock text follows the recipient's language; configured overrides are preserved) | command | `/friend remove <player>` | ultisocial.use | player | player | brief | FriendCommand#removeFriend, FriendService#removeFriend |
| ultisocial.friend.requests | Open the received friend requests as cards with the sender and the seconds left. With a sender's name, which is what the `[View request]` button in chat runs, open the window for that request. The window offers Deny and Accept, checks the request again on each click, closes when the request expires and answers nothing when it is closed | command | `/friend requests [player]` | ultisocial.use | player | player | brief | FriendCommand#viewRequests, FriendCommand#viewRequest, SocialMenus#openRequests, FriendService#answerRequest |
| ultisocial.friend.tp | Teleport the sender to an online friend, subject to `tp_to_friend.enabled` and a per-sender cooldown (`tp_to_friend.cooldown`); uses the framework's `TeleportService` if a bean is available, otherwise falls back to `Player#teleport` directly. The command and menu send success and start cooldown only when Bukkit returns true or the synchronous framework call moves the sender to the requested world and coordinates. A friend with a block in either direction is refused with `messages.blocked`, before presence and cooldown are checked. Every other reply (disabled, not a friend, offline, cooldown, success) comes from the language file | command | `/friend tp <player>` | ultisocial.use | player | player | brief | FriendCommand#teleportToFriend, FriendService#refuseIfBlocked, FriendService#canTeleport |
| ultisocial.friend.unblock | Remove a player from the sender's blacklist by name. Replies use the language file; the configuration key `messages.player_unblocked`, which nothing ever read, is removed (`UltiKits/UltiSocial#23`) | command | `/friend unblock <player>` | ultisocial.use | player | player | brief | FriendCommand#unblockPlayer, FriendService#unblockByName |

Unblocking from the menu or command deletes all rows for the selected blocker and blocked UUIDs. Success requires a positive delete count and a storage check that finds no remaining row for that direction.

The remove, tp, msg and unblock subcommands read the current list from storage and refuse a name that matches multiple UUIDs, ignoring case. When a pair has duplicate rows, only the name on the row with the lowest ID counts, as in the menus.
The names they compare are the stored ones, which `ultisocial.event.stored-name-update` brings up to date.

### Friends hidden from a player

`Presence` holds the one rule for who counts as online: a player hidden from the viewer (`Player#canSee` is false, whichever plugin
hides them) is offline for that viewer. `/friend list`, `add`, `tp` and `msg`, both menus and all three friend notices follow it, with
the same replies as for a player who is offline. Completion of `add` and `block` lists the online players the sender can see;
`remove`, `tp` and `msg` complete friends whether they are online or not. Commands and replies for players who can see the friend are unaffected,
and so is anything the hidden player starts: their request can be listed, accepted or denied, and their private message arrives.

### Friends with a block

A friendship and a block, in one or both directions, can be stored for the same two players. The friendship is kept, but while there is a
block neither can use it to reach the other:

- Commands use `FriendService#refuseIfBlocked`. The dialog uses `SocialMenus#check` for messaging and
  teleport in the friend menu. It reads both directions from storage, before the target's presence, and answers with `messages.blocked`.
  If the read fails, the action ends without teleport, message or cooldown.
- Commands use `FriendService#findOnlineFriend`. The menu loads both block directions with `menuBlockedIds` and shows the friend
  as offline. Online, offline and world arrival notices are also suppressed.
- `FriendService#getUnblockedFriends` supplies completion of `tp` and `msg`. `remove` completes every friend.
- Nothing is removed automatically. `/friend remove`, confirmed removal in the menu and a repeated `/friend block` end the friendship;
  unblocking makes it usable again.

## GUI

Both flows use UiPage with a dark panel and plain dialog fallback. The fallback uses white default headings, details and button labels with vanilla text shadows. Custom friend list titles keep their formatting. Each page holds up to eight cards. Page controls appear only for multiple pages. Storage failures are logged and reported to online players. Completed actions report their result even after the dialog closes. In the panel the result has its own bar and the header stays. Only a page with seven or eight cards has no space for the bar and shows the result at the right of the header.
The viewer must still be online, alive, in the same world and authorized when acting.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.gui.add-friend | Lists the online players the viewer can see, without friends. Select one or type a name to send a request under the rules of `/friend add`. The page shows the result. A refused name stays in the form with the reason; a hidden player gets the same reply as an offline one | gui | Add a friend on `/friend` | ultisocial.use | player | player | brief | SocialMenus#add, FriendService#requestFriend |
| ultisocial.gui.block-player | Lists the online players the viewer can see, without blocked players. Select one or type the name of an online or known offline player. The confirmation states that a friendship ends for good, what neither player can do and what stays the same. It follows the rules of `/friend block` | gui | Block a player on `/friend blocklist`, Block on a friend's profile | ultisocial.use | player | player | brief | SocialMenus#confirmBlock, FriendService#block |
| ultisocial.gui.block-list | Choose a blocked player by name and block time. Read the optional reason across pages before unblocking. Back returns to the original page. The list also links to friends and, with Block a player, to `ultisocial.gui.block-player`. | gui | `ultisocial.friend.blocklist` | n/a | n/a | player | brief | SocialMenus#openBlacklist |
| ultisocial.gui.friend-list | Cards show framed portraits, names, pixel stars and presence. A single entry spans the panel. Details include the add date and, for visible online friends, world and mode. Write a private message to an online friend (grey with the reason while they are offline), teleport to visible online friends when enabled, change favorite status, or review the name and date before removal. Block a friend after a confirmation that names the consequences. Cancel is the first action. Add a friend opens `ultisocial.gui.add-friend`. Teleport rechecks visibility, storage, both block directions and cooldown. | gui | `ultisocial.friend.open` | n/a | n/a | player | brief | SocialMenus#openFriends, SocialMenus#message, SocialMenus#teleport, SocialMenus#change |

Unblock and favorite clicks target the UUID of the selected entry, even when stored names match.

When the current page disappears during a refresh, both menus show the last remaining page. An empty list stays on page one.

## Player Presence Notifications

`SocialListener` — class-level `@EventListener`. Its five `@EventHandler` methods are catalogued here.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.event.friend-offline-notify | Notify every online friend who can see the quitting player and has no block with them in either direction, using `NotificationService` if a bean is available, otherwise a plain chat message; runs first (`LOWEST`), so a plugin that shows a hidden player again while they quit does not change who is told. A separate handler clears the quitting player's friend/blacklist caches regardless of the notification toggle. The notification text is `messages.friend_offline` (stock text follows the recipient's language; configured overrides are preserved) | event | quit the server while at least one online friend is watching, with `notifications.friend_offline: true` | n/a | n/a | internal | brief | SocialListener#onPlayerQuit, SocialListener#clearCacheOnQuit |
| ultisocial.event.friend-online-notify | Notify every online friend who can see the joining player and has no block with them in either direction, using `NotificationService` if a bean is available, otherwise a plain chat message; runs last (`MONITOR`), after the join listeners in which plugins hide players. A player hidden only after the join event is still announced. The notification text is `messages.friend_online` (stock text follows the recipient's language; configured overrides are preserved) | event | join the server while at least one online friend is watching, with `notifications.friend_online: true` | n/a | n/a | internal | brief | SocialListener#onPlayerJoin |
| ultisocial.event.friend-world-arrival | Opt-in notice only to unblocked friends already in the destination world who can see the arriving player; never to self, strangers or friends elsewhere. Login and same-world teleport do not count. Explicit denial of `ultisocial.notify.world` suppresses receiving and announcing arrivals (unset/granted allows both). Per-arriving-player monotonic cooldown spans destinations; only delivered batches consume it, suppressed events do not extend it, quit/unload resets it. Uses `NotificationService` when available, otherwise chat; `social.friend.world.changed` supplies `<player>` and `<world>` in the recipient's language | event | switch worlds with `notifications.friend_world_change.enabled: true` | ultisocial.notify.world (explicit deny opts out) | n/a | player | brief | SocialListener#onPlayerChangedWorld, FriendService#isBlocked |
| ultisocial.event.stored-name-update | When a player joins, compare their current name with the name stored for their UUID in every `friendships` row (`friend_name`) and `blacklist` row (`blocked_name`), and write only that column of only the rows that differ, letter case included. The tables are read and written off the server thread; a row removed meanwhile is not restored and a nickname or favorite changed meanwhile is kept. Then cached lists that still hold the old name are dropped, so commands, completion and newly opened menus show the new name without a rejoin. Names of this player's pending requests change at once. A failure logs `social.log.name.update.failed` once, does not affect the join, and is retried on the next join. Until a renamed player joins, their old name stays in use (`UltiKits/UltiSocial#108`) | event | join the server under a name that differs from the stored one | n/a | n/a | internal | brief | SocialListener#updateNamesOnJoin, FriendService#updateStoredNames |

## Lifecycle Hooks

As of UltiTools 6.3.0 the framework's `reloadSelf()` and `unregisterSelf()` are `final` template
methods. This module's former overrides of both only logged a literal English line and never
called `super`, so they were deleted rather than renamed (`UltiKits/UltiSocial#13`): it has no
`onUnregister()` hook and prints no reload or unload line of its own. It does have an `onReload()`
hook, added by `UltiKits/UltiSocial#15`, whose only work is the removed-key check of
`ultisocial.lifecycle.removed-key-warning` (also run when the module is enabled).
`ConfigManager#reloadConfigs` re-initialises, in place, the same `SocialConfig` instance the
container injected into `FriendService`, and `FriendCommand`, `SocialMenus` and `SocialListener`
read it through `FriendService#getConfig()` at call time, so `/ul reload UltiSocial` (or bare
`/ul reload`, which reloads every module) changes what the next command does.
`ultisocial.lifecycle.reload` supersedes `ultisocial.event.module-reload` (retired with
`UltiKits/UltiSocial#13`; its earlier checklist verdict recorded the defect, not this behaviour).

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.lifecycle.reload | `/ul reload UltiSocial` re-reads `config/social.yml` into the running module, so an edited `tp_to_friend.enabled` governs the next `/friend tp` without a restart; the framework logs its own `Module 'UltiSocial' reloaded.` line and this module adds no reload work of its own beyond the removed-key check of `ultisocial.lifecycle.removed-key-warning`, which prints a line only while `config/social.yml` still holds a key this version no longer reads. Before `UltiKits/UltiSocial#13` the module's reload override replaced the framework's reload and only logged `UltiSocial configuration reloaded!`, so the reload reported success without reloading anything and an edit took effect only after a restart | event | `/ul reload UltiSocial`, or bare `/ul reload` (framework calls `reloadSelf()`, which reloads configuration, refreshes language, runs the `@ConditionalOnConfig` drift check and logs its own per-module line; this module declares no `/friend reload` subcommand) | n/a | n/a | admin | brief | FriendCommand#teleportToFriend |
| ultisocial.lifecycle.removed-key-warning | When the module is enabled and again on every reload of it (`/ul reload` or `/ul reload UltiSocial`), read the operator's own `config/social.yml` and, for each key this version no longer reads that is still in it, log one console WARNING naming the file, the key, what became of the setting and that the key can be deleted. The keys are `notifications.friend_join_world`, removed by UltiKits/UltiSocial#15 (it never had any effect; it stays unused; the warning now directs operators to explicitly opt in through `notifications.friend_world_change.enabled` and its cooldown, implemented for UltiKits/UltiSocial#21), and `messages.player_blocked` and `messages.player_unblocked`, removed by UltiKits/UltiSocial#23 (nothing ever read them; the block and unblock replies come from the language file); the framework writes a declared default only for a missing key and never deletes one, so every server that ran an earlier version still has them. The console line is rendered in `fallback-language`. A missing or unparseable file produces no warning, and an error inside the check itself is logged as one warning and never stops the module enabling or reloading. The file checked is the one `SocialConfig` binds (its `@ConfigEntity` value), not a second copy of its path | event | module enable (server start, or loading the module) and every reload of it: bare `/ul reload`, which reloads every module, or `/ul reload UltiSocial` | n/a | n/a | admin | brief | UltiSocial#registerSelf, UltiSocial#onReload, RemovedConfigKeys#warnAboutLeftovers |
| ultisocial.lifecycle.legacy-text-defaults | Exact stock 6.x title and message values, in either shipped language, follow the recipient locale through `Messages`; an operator-authored value stays literal and retains legacy formatting. UltiSocial never rewrites those YAML values; the framework can still maintain comments and fill missing keys | event | start or reload with an existing `config/social.yml` | n/a | n/a | admin | brief | ConfigTextDefaults |

## Scheduled Tasks

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.task.cleanup-expired-requests | Automatically remove expired pending friend requests (older than `request_timeout` seconds) from the in-memory queue, on a fixed 1200-tick (1-minute) period | scheduled | runs automatically every 1200 ticks (1 minute) while the server is up | n/a | n/a | internal | none | FriendService#cleanupExpiredRequests |

## Data Persistence

Both this module's `@Table` entities record a relationship between TWO players, and both are
genuinely written to the framework's `DataOperator` (unlike, e.g., UltiChat's channel membership,
which is in-memory only) — a friendship or a block therefore survives a server restart. Only the
FRIENDSHIP side is visible from EITHER account: it is stored as two rows, one per direction,
created and removed together. A block is stored as exactly ONE row (`blocker -> blocked`), and
`FriendService#getBlacklist` queries only by the blocker's own `player_uuid` — the blocked player
gets no notice when it happens and cannot see it in their own `/friend blocklist`; only the
blocker's own list ever shows the relationship. While the block exists, friend requests, teleports
and private messages between the two are answered with `messages.blocked`, whichever of them acts.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.storage.friendship-and-blacklist-survive-restart | A friendship is stored as TWO `FriendshipData` rows (one per direction, `@Table("friendships")`), created together by `acceptRequest` and removed together by `removeFriend`, and is visible from EITHER account's own `/friend list` after a restart with no command re-run needed on either side; a block is stored as ONE `BlacklistData` row (`@Table("blacklist")`, one-directional by design — `isBlocked` checks both directions at READ time via two `isBlockedBy` calls, but `getBlacklist` itself only ever returns the blocker's own rows), so it survives a restart but is visible ONLY from the blocker's own `/friend blocklist` — the blocked player has no symmetric view of it at all | persistence | accept a friend request (for the friendship side, visible from both accounts), or block a player (for the blacklist side, visible only from the blocker's own account), then restart the server and check `/friend list`/`/friend blocklist` | n/a | n/a | admin | detailed | FriendshipData#FriendshipData, BlacklistData#BlacklistData, FriendService#getFriends, FriendService#getBlacklist |

## Configuration

Every `@ConfigEntry`-annotated field on this module's one `@ConfigEntity` class (19 keys total,
matching the reconciliation table's own `@ConfigEntry` count of 19 exactly). This module ships NO
`config/social.yml` resource under `src/main/resources` — the file is generated entirely from
these `@ConfigEntry` field defaults the first time the module boots. The framework writes the stock
Chinese title and ten message values. The module leaves these values on disk and renders either
language's stock values in the recipient's language (`ultisocial.lifecycle.legacy-text-defaults`).

Two keys, `messages.player_blocked` and `messages.player_unblocked`, were declared but never read:
the block and unblock replies were fixed text, and now come from the language file. They are
removed (`UltiKits/UltiSocial#23`); an operator's file that still holds them gets a warning
(`ultisocial.lifecycle.removed-key-warning`).

The historical `notifications.friend_join_world` key remains removed (`UltiKits/UltiSocial#15`):
its old values never activate the new feature. `UltiKits/UltiSocial#21` instead implements world
arrival notices using two distinct opt-in keys below. A fresh file has no old key; an existing
file keeps it and receives updated guidance naming the new keys. No automatic migration is performed.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.config.social.gui_title | The friend list GUI's own title template, `{COUNT}`/`{MAX}` placeholders | config | `config/social.yml: gui_title (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | SocialMenus#friendTitle |
| ultisocial.config.social.max_friends | Maximum number of friends per player (range 1-500, enforced by `@Range`); checked for the sender on send and both players on acceptance | config | `config/social.yml: max_friends (default: 50)` | n/a | n/a | admin | brief | FriendService#sendRequest, FriendService#acceptRequest |
| ultisocial.config.social.messages.already_friends | Message shown when the sender tries to friend-request someone already on their friends list | config | `config/social.yml: messages.already_friends (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#sendRequest |
| ultisocial.config.social.messages.blocked | Message shown when a friend request, its acceptance, a teleport to a friend or a private message is refused because either party has blocked the other (bidirectional check), and when choosing Teleport or sending a message to that friend in the dialog | config | `config/social.yml: messages.blocked (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#sendRequest, FriendService#acceptRequest, FriendService#refuseIfBlocked |
| ultisocial.config.social.messages.friend_added | Message shown to BOTH players when a friend request is accepted | config | `config/social.yml: messages.friend_added (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#acceptRequest |
| ultisocial.config.social.messages.friend_offline | Notification sent to online friends when a player disconnects | config | `config/social.yml: messages.friend_offline (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | SocialListener#onPlayerQuit |
| ultisocial.config.social.messages.friend_online | Notification sent to online friends when a player joins | config | `config/social.yml: messages.friend_online (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | SocialListener#onPlayerJoin |
| ultisocial.config.social.messages.friend_removed | Message shown to the player who removed a friend (the other side receives no message) | config | `config/social.yml: messages.friend_removed (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#removeFriend |
| ultisocial.config.social.messages.max_friends_reached | Message shown when the acting player would exceed `max_friends` | config | `config/social.yml: messages.max_friends_reached (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#sendRequest, FriendService#acceptRequest |
| ultisocial.config.social.messages.request_denied | Message shown to the DENYING player (the one who ran `/friend deny`, i.e. the original request's receiver) confirming the denial went through — NOT sent to the original sender, who receives no notification of the denial at all | config | `config/social.yml: messages.request_denied (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#denyRequest |
| ultisocial.config.social.messages.request_received | Message shown to the receiver when a friend request arrives. The seconds left and a `[View request]` button follow it on the same line. The stock text has no command: pointing at the button shows it | config | `config/social.yml: messages.request_received (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#sendRequest |
| ultisocial.config.social.messages.request_sent | Message shown to the sender when a friend request is successfully queued | config | `config/social.yml: messages.request_sent (default: stock text follows the recipient’s language)` | n/a | n/a | admin | brief | FriendService#sendRequest |
| ultisocial.config.social.notifications.friend_offline | Enable the friend-offline chat/notification-service message | config | `config/social.yml: notifications.friend_offline (default: true)` | n/a | n/a | admin | brief | SocialListener#onPlayerQuit |
| ultisocial.config.social.notifications.friend_online | Enable the friend-online chat/notification-service message | config | `config/social.yml: notifications.friend_online (default: true)` | n/a | n/a | admin | brief | SocialListener#onPlayerJoin |
| ultisocial.config.social.notifications.friend_world_change.cooldown | Seconds between delivered world arrival batches for each arriving player, shared across destinations (range 0–3600; 0 disables throttling); only eligible deliveries consume it; suppressed changes do not restart it; quit or unload resets it | config | `config/social.yml: notifications.friend_world_change.cooldown (default: 30)` | n/a | n/a | admin | brief | SocialListener#onPlayerChangedWorld |
| ultisocial.config.social.notifications.friend_world_change.enabled | Enable world arrival notices to visible, unblocked destination friends, excluding login and same-world teleport; live reload supported, old `friend_join_world` stays unused | config | `config/social.yml: notifications.friend_world_change.enabled (default: false)` | n/a | n/a | admin | brief | SocialListener#onPlayerChangedWorld |
| ultisocial.config.social.request_timeout | Friend request expiry, in seconds (range 10-3600, enforced by `@Range`); checked by the 1-minute scheduled sweep, on `/friend add` in both directions, inline on `/friend accept` (a request past this age is treated as `request_expired` even if the sweep has not yet removed it), and inline on `/friend requests`/`getPendingRequests` (an expired request is filtered out of the view before it is shown) — NOT checked by `/friend deny`, which removes a request by sender name unconditionally whether or not it has expired | config | `config/social.yml: request_timeout (default: 60)` | n/a | n/a | admin | brief | FriendService#cleanupExpiredRequests, FriendService#sendRequest, FriendService#acceptRequest, FriendService#getPendingRequests, FriendRequest#isExpired |
| ultisocial.config.social.tp_to_friend.cooldown | Per-sender cooldown between successful command or friend-list teleports, in seconds (range 0-3600, enforced by `@Range`) | config | `config/social.yml: tp_to_friend.cooldown (default: 30)` | n/a | n/a | admin | brief | FriendService#canTeleport, FriendService#getRemainingCooldown |
| ultisocial.config.social.tp_to_friend.enabled | Enable the `/friend tp` command and the friend-list GUI's own Teleport action entirely | config | `config/social.yml: tp_to_friend.enabled (default: true)` | n/a | n/a | admin | brief | FriendCommand#teleportToFriend, SocialMenus#openFriends |

### Reconciliation note (@ConditionalOnConfig)

The line-start form of the canonical command reports exactly 0 `@ConditionalOnConfig` sites in
this repository — every bean this module registers (`FriendCommand`, `FriendService`,
`SocialListener`, `SocialMenus`) is unconditional at component-scan time. This is the 0-against-0 line the
reconciliation table states rather than omits.

## Language

Two JUnit guards (`UltiSocialLanguageCatalogueTest`, `UltiSocialCjkLiteralScopeTest`) fail the build
when a referenced key is missing, placeholder counts differ across languages, or an unapproved Chinese literal appears in main code.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultisocial.i18n.language | English and Simplified Chinese built-in text uses `Messages`. With framework `language: auto`, the locale follows each client; `fallback-language` defines the console and missing-locale fallback | config | framework `config.yml` and module `messages/<locale>.yml` | n/a | both | admin | none | `messages/en.yml`, `messages/zh.yml` |
