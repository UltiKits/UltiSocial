package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.util.Presence;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.services.TeleportService;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.scheduling.TaskRetiredException;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

import java.text.BreakIterator;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

import static com.ultikits.ultitools.ui.layout.Node.*;

@Service
public class SocialMenus {
    private static final int SIZE = 8;
    private static final Style CARD = Style.builder().padding(2)
        .fill(Theme.DARK.surface()).border(Theme.DARK.border()).borderWidth(1).build();
    @Autowired private UltiToolsPlugin plugin;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    @Autowired private UiService ui;
    @Autowired private Scheduler scheduler;
    @Autowired(required = false) private TeleportService teleportService;

    private enum Op { OPEN, PAGE, BACK, FRIENDS, REQUESTS, TP, MSG, STAR, REMOVE, UNBLOCK }
    private record Action(Op op, int page, Entry entry) {
        Action(Op op, Entry entry) { this(op, 0, entry); }
    }
    private record Entry(UUID id, String row, String name, String alias, boolean starred,
                         boolean blocked, String reason, long time) {
        String key() { return id + "-" + row; }
    }
    private record State(boolean blocks, List<Entry> rows, int page, Entry selected, boolean confirm, Text status) {
        int pages() { return Math.max(1, Math.ceilDiv(rows.size(), SIZE)); }
        State select(Entry e, boolean ask) { return new State(blocks, rows, page, e, ask, null); }
    }

    private final Map<UUID, Object> latest = new ConcurrentHashMap<>();

    public void openFriends(Player viewer) { open(viewer, false); }
    public void openBlacklist(Player viewer) { open(viewer, true); }

    private void open(Player viewer, boolean blocks) {
        var token = new Object();
        var world = viewer.getWorld().getUID();
        var owner = viewer.getUniqueId();
        latest.put(owner, token);
        scheduler.async().supply(() -> load(owner, blocks, 1, null)).thenAcceptAsync(state -> {
            if (!valid(viewer, world, token)) {
                latest.remove(owner, token);
                return;
            }
            UiPage.of(state).<Object>view(s -> view(viewer, s))
                .onAsync((s, a) -> valid(viewer, world, token)
                    ? act(viewer, s, a, world, token).exceptionally(error -> {
                        report(viewer, error);
                        return UiPage.end();
                    }) : unavailable(viewer))
                .show(ui, viewer).result().whenComplete((ignored, error) -> latest.remove(owner, token));
        }, scheduler.entity(viewer)).whenComplete((ignored, error) -> {
            if (error != null) {
                latest.remove(owner, token);
                report(viewer, error);
            }
        });
    }

    private void report(Player viewer, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof TaskRetiredException || cause instanceof RejectedExecutionException) return;
        plugin.getLogger().error(messages.plain(label("failed")), cause);
        scheduler.entity(viewer).run(() -> {
            if (viewer.isOnline()) messages.send(viewer, label("failed"));
        });
    }

    private CompletionStage<Optional<State>> unavailable(Player viewer) {
        if (viewer.isOnline()) messages.send(viewer, label("changed"));
        return done(null);
    }

    private boolean valid(Player viewer, UUID world, Object token) {
        return latest.get(viewer.getUniqueId()) == token && eligible(viewer, world);
    }

    private boolean eligible(Player viewer, UUID world) {
        return viewer.isOnline() && !viewer.isDead()
            && viewer.getWorld().getUID().equals(world) && viewer.hasPermission("ultisocial.use");
    }

    private State load(UUID owner, boolean blocks, int page, Text feedback) {
        var blocked = blocks ? Set.<String>of() : friends.menuBlockedIds(owner);
        var rows = blocks ? friends.menuBlocks(owner).stream().map(b ->
            new Entry(UUID.fromString(b.getBlockedUuid()), b.getId(), b.getBlockedName(), null,
                false, true, b.getReason(), b.getCreatedTime())).toList()
            : friends.menuFriends(owner).stream().map(f ->
            new Entry(UUID.fromString(f.getFriendUuid()), f.getId(), f.getFriendName(), f.getNickname(),
                f.isFavorite(), blocked.contains(f.getFriendUuid()), null, f.getCreatedTime())).toList();
        return new State(blocks, rows, Math.min(page, Math.max(1, Math.ceilDiv(rows.size(), SIZE))), null, false, feedback);
    }

    private Text msg(String key, Arg... args) { return Text.of(messages.key(key), args); }
    private Text label(String key) { return msg("social.gui." + key); }
    private Text name(Entry e) {
        var player = Arg.string("player", e.name);
        return msg("social.gui.friend.name", Arg.string("player", e.alias == null ? e.name : e.alias),
            Arg.text("favorite", e.starred ? label("favorite.star") : Text.plain("")),
            Arg.text("nickname", e.alias == null ? Text.plain("") : msg("social.gui.nickname", player)));
    }
    private Text date(Entry e, boolean blocks) {
        String pattern = blocks ? "yyyy-MM-dd HH:mm" : "yyyy-MM-dd";
        return msg(blocks ? "social.gui.blocked.time" : "social.gui.added.time",
            Arg.string("time", new SimpleDateFormat(pattern).format(new Date(e.time))));
    }

    private Text panel(Player viewer, Text source) {
        String value = PlainTextComponentSerializer.plainText().serialize(messages.render(source, viewer));
        return Text.plain(value.replaceAll("(?i)[&§](?:#[0-9a-f]{6}|[0-9a-fk-orx])", "").replaceAll("\\R+", " "));
    }

    private Node<Action> button(Player viewer, String key, Op op, Entry e, Tone tone) {
        return Controls.button(panel(viewer, label(key)), new Action(op, e), tone).key(op + (e == null ? "" : "-" + e.key()));
    }

    private UiIntent<?> view(Player viewer, State s) {
        if (s.confirm) return Confirm.builder(panel(viewer, label("remove"))).theme(Theme.DARK)
            .addBody(panel(viewer, name(s.selected)))
            .yes(panel(viewer, label("remove"))).yesTone(Tone.DANGER).no(panel(viewer, label("return"))).build();
        if (s.selected != null) return detail(viewer, s);
        int count = s.rows.size();
        var config = friends.getConfig();
        var title = s.blocks ? msg("social.gui.blocklist.title", Arg.number("count", count))
            : ConfigTextDefaults.GUI_TITLE.title(messages, config.getGuiTitle(), count, config.getMaxFriends());
        var plain = Choice.<Action>builder(title).theme(Theme.DARK).columns(1);
        var cards = new ArrayList<Node<Action>>();
        for (var e : s.rows.stream().skip((s.page - 1L) * SIZE).limit(SIZE).toList()) {
            boolean online = !e.blocked && Presence.find(viewer, e.id) != null;
            Text status = s.blocks ? date(e, true) : msg(online ? "social.status.online" : "social.status.offline");
            var caption = msg("social.gui.card", Arg.text("name", name(e)), Arg.text("status", status));
            plain.option(ChoiceOption.builder(new Action(Op.OPEN, e), name(e)).detail(status).tooltip(caption).build());
            Node<Action> secondary = s.blocks ? Node.<Action>text(panel(viewer, status)).overflow(Overflow.ELLIPSIS)
                : Badge.of(panel(viewer, status), online ? Tone.SUCCESS : Tone.DEFAULT);
            cards.add(target(panel(viewer, caption), new Action(Op.OPEN, e), box(CARD, row(3, icon(UiIcon.head(e.id), 16),
                fill(column(0, Node.<Action>text(panel(viewer, name(e))).overflow(Overflow.ELLIPSIS), secondary)))))
                .key("open-" + e.key()).hint(caption));
        }
        Node<Action> body = cards.isEmpty()
            ? EmptyState.<Action>builder(s.blocks ? label("blocklist.empty.name") : msg("social.list.empty")).build()
            : grid(2, 2, cards);
        var info = s.status != null ? s.status : msg("social.gui.page", Arg.number("page", s.page), Arg.number("total", s.pages()));
        plain.addBody(info);
        if (cards.isEmpty()) plain.addBody(s.blocks ? label("blocklist.empty.name") : msg("social.list.empty"));
        if (s.page > 1) plain.option(new Action(Op.PAGE, s.page - 1, null), label("prev.page"));
        if (s.page < s.pages()) plain.option(new Action(Op.PAGE, s.page + 1, null), label("next.page"));
        Node<Action> footer = s.pages() > 1 ? Controls.pages(s.page, s.pages(), p -> new Action(Op.PAGE, p, null)) : null;
        int pending = s.blocks ? 0 : friends.getPendingRequests(viewer.getUniqueId()).size();
        if (s.blocks || pending > 0) {
            plain.option(new Action(s.blocks ? Op.FRIENDS : Op.REQUESTS, null),
                s.blocks ? label("back") : msg("social.gui.requests", Arg.number("count", pending)));
            Node<Action> other = s.blocks ? button(viewer, "back", Op.FRIENDS, null, Tone.DEFAULT)
                : Controls.button(panel(viewer, msg("social.gui.requests", Arg.number("count", pending))), new Action(Op.REQUESTS, null)).key("requests");
            footer = footer == null ? other : row(2, fill(other), fill(footer));
        }
        var layout = Layout.<Action>builder(panel(viewer, title)).theme(Theme.DARK)
            .root(column(1, Node.<Action>text(panel(viewer, info)).overflow(Overflow.ELLIPSIS), body));
        if (footer != null) layout.footer(footer);
        if (!cards.isEmpty() || s.blocks || pending > 0) layout.fallback(plain.build());
        return layout.build();
    }

    // Keep the full original in the tooltip and plain dialog, even for an oversized word.
    private UiComponent<Action> reasonLines(Text reason) {
        return scope -> {
            String value = scope.plain(reason);
            var breaks = BreakIterator.getLineInstance(scope.locale());
            breaks.setText(value);
            var lines = new ArrayList<Node<Action>>();
            int start = 0;
            for (int end = breaks.next(); end != BreakIterator.DONE; end = breaks.next()) {
                var candidate = Text.plain(value.substring(start, end).stripTrailing());
                if (scope.width(candidate, FontSize.BODY, false) <= scope.width()) continue;
                int last = breaks.preceding(end);
                breaks.next();
                if (last <= start) continue;
                lines.add(Node.<Action>text(Text.plain(value.substring(start, last).strip())).overflow(Overflow.ELLIPSIS));
                start = last;
                if (lines.size() == 5) break;
            }
            lines.add(Node.<Action>text(Text.plain(value.substring(start).strip())).overflow(Overflow.ELLIPSIS));
            return column(1, lines);
        };
    }

    private Layout<Action> detail(Player viewer, State s) {
        Entry e = s.selected;
        var lines = new ArrayList<Node<Action>>();
        var plain = Choice.<Action>builder(name(e)).theme(Theme.DARK).option(new Action(Op.BACK, e), label("return"));
        plain.addBody(date(e, s.blocks));
        lines.add(text(date(e, s.blocks)));
        var back = button(viewer, "return", Op.BACK, e, Tone.DEFAULT);
        Node<Action> main;
        if (s.blocks) {
            if (e.reason != null && !e.reason.isEmpty()) {
                Text reason = msg("social.gui.block.reason", Arg.string("reason", e.reason));
                plain.addBody(reason);
                Text readable = panel(viewer, reason);
                lines.add(hover(readable, reason, reasonLines(readable)));
            }
            lines.add(text(label("unblock.hint")));
            plain.addBody(label("unblock.hint")).option(new Action(Op.UNBLOCK, e), label("unblock.action"));
            main = button(viewer, "unblock.action", Op.UNBLOCK, e, Tone.PRIMARY);
        } else {
            Player target = e.blocked ? null : Presence.find(viewer, e.id);
            Text status = msg(target == null ? "social.status.offline" : "social.status.online");
            plain.addBody(status);
            lines.add(Badge.of(panel(viewer, status)));
            if (target != null) {
                Text world = msg("social.gui.world", Arg.string("world", target.getWorld().getName()));
                lines.add(hover(panel(viewer, world), world, Node.<Action>text(panel(viewer, world)).overflow(Overflow.ELLIPSIS)));
                Text mode = msg("social.gui.mode", Arg.text("mode", msg("social.gamemode." +
                    target.getGameMode().name().toLowerCase(Locale.ROOT))));
                lines.add(text(mode));
                plain.addBody(world).addBody(mode);
            }
            lines.add(row(2, fill(button(viewer, e.starred ? "unfavorite" : "favorite.add", Op.STAR, e, Tone.DEFAULT)),
                fill(button(viewer, "remove", Op.REMOVE, e, Tone.DANGER))));
            plain.option(new Action(Op.STAR, e), label(e.starred ? "unfavorite" : "favorite.add"))
                .option(new Action(Op.MSG, e), label("message"))
                .option(ChoiceOption.builder(new Action(Op.REMOVE, e), label("remove")).tone(Tone.DANGER).build());
            main = button(viewer, "message", Op.MSG, e, Tone.PRIMARY);
            if (friends.getConfig().isTpToFriendEnabled()) {
                plain.option(new Action(Op.TP, e), label("teleport"));
                main = row(2, fill(main), fill(button(viewer, "teleport", Op.TP, e, Tone.PRIMARY)));
            }
        }
        if (s.status != null) {
            lines.add(text(panel(viewer, s.status)));
            plain.addBody(s.status);
        }
        return Layout.<Action>builder(panel(viewer, name(e))).theme(Theme.DARK).fallback(plain.build()).root(column(3, lines)).footer(row(2, fill(back), fill(main).weight(2))).build();
    }

    private static CompletionStage<Optional<State>> done(State s) {
        return CompletableFuture.completedFuture(Optional.ofNullable(s));
    }

    private CompletionStage<Optional<State>> act(Player viewer, State s, Object answer, UUID world, Object token) {
        UUID owner = viewer.getUniqueId();
        if (s.confirm && !Boolean.TRUE.equals(answer)) return done(s.select(s.selected, false));
        Action a = s.confirm ? new Action(Op.REMOVE, s.selected) : (Action) answer;
        Entry e = a.entry;
        return switch (a.op) {
            case OPEN -> s.selected != null ? done(s) : scheduler.async().supply(() -> {
                State fresh = load(owner, s.blocks, s.page, null);
                var current = fresh.rows.stream().filter(row -> row.key().equals(e.key())).findFirst();
                return UiPage.next(fresh.select(current.orElse(null), false));
            });
            case PAGE -> scheduler.async().supply(() -> UiPage.next(load(owner, s.blocks, a.page, null)));
            case BACK -> scheduler.async().supply(() -> UiPage.next(load(owner, s.blocks, s.page, null)));
            case FRIENDS -> scheduler.async().supply(() -> UiPage.next(load(owner, false, 1, null)));
            case REQUESTS -> {
                if (friends.getPendingRequests(owner).isEmpty()) yield done(new State(false, s.rows, s.page, null, false, msg("social.requests.empty")));
                scheduler.entity(viewer).runLater(1, () -> {
                    if (eligible(viewer, world) && !friends.getPendingRequests(owner).isEmpty())
                        viewer.performCommand("friend requests");
                    else if (viewer.isOnline()) messages.send(viewer, label("changed"));
                });
                yield done(null);
            }
            case TP, MSG -> scheduler.entity(viewer).supply(() -> valid(viewer, world, token))
                .thenCompose(ok -> ok ? scheduler.async().supply(() -> check(owner, e)) : CompletableFuture.completedFuture(null))
                .thenApplyAsync(result -> {
                    if (result == null || !valid(viewer, world, token)) return UiPage.end();
                    return contact(viewer, s, a, result);
                }, scheduler.entity(viewer));
            case REMOVE, STAR, UNBLOCK -> {
                if (a.op == Op.REMOVE && !s.confirm) yield done(s.select(e, true));
                yield scheduler.serial("social-menu").supply(() -> latest.get(owner) == token
                    ? change(owner, a) : label("changed"))
                    .thenComposeAsync(result -> {
                        if (viewer.isOnline()) messages.send(viewer, result);
                        if (!valid(viewer, world, token)) return done(null);
                        return scheduler.async().supply(() -> UiPage.next(load(owner, s.blocks, s.page, result)));
                    }, scheduler.entity(viewer));
            }
        };
    }

    private enum Access { BLOCKED, MISSING, ALLOWED }
    private Access check(UUID owner, Entry e) {
        if (friends.isCurrentlyBlocked(owner, e.id)) return Access.BLOCKED;
        if (friends.menuFriends(owner).stream().anyMatch(f ->
                e.row.equals(f.getId()) && e.id.toString().equals(f.getFriendUuid()))) return Access.ALLOWED;
        friends.clearCache(owner);
        friends.clearCache(e.id);
        return Access.MISSING;
    }

    private Optional<State> contact(Player viewer, State s, Action a, Access access) {
        var e = a.entry;
        var config = friends.getConfig();
        var player = Arg.string("player", e.name);
        Player target = Presence.find(viewer, e.id);
        Text feedback;
        if (access == Access.BLOCKED) feedback = ConfigTextDefaults.BLOCKED_MESSAGE.player(messages, config.getBlockedMessage(), e.name);
        else if (access == Access.MISSING) feedback = msg("social.not.friend", player);
        else if (target == null || !target.isOnline()) feedback = msg("social.friend.not.online", player);
        else if (a.op == Op.MSG) feedback = msg("social.msg.use.command", player);
        else if (!config.isTpToFriendEnabled()) feedback = msg("social.tp.disabled");
        else if (!friends.canTeleport(viewer.getUniqueId())) {
            feedback = msg("social.tp.cooldown", Arg.number("seconds", friends.getRemainingCooldown(viewer.getUniqueId())));
            messages.send(viewer, feedback);
            return UiPage.next(new State(false, s.rows, s.page, e, false, feedback));
        } else {
            friends.teleportToFriend(viewer, target, e.name, teleportService);
            return UiPage.end();
        }
        messages.send(viewer, feedback);
        return UiPage.end();
    }

    private Text change(UUID owner, Action a) {
        Entry e = a.entry;
        Text result = label("changed");
        if (a.op == Op.UNBLOCK) {
            boolean present = friends.menuBlocks(owner).stream().anyMatch(b ->
                Objects.equals(e.row, b.getId()) && e.id.toString().equals(b.getBlockedUuid()));
            result = present && friends.removeFromBlacklist(owner, e.id)
                ? msg("social.player.unblocked", Arg.string("player", e.name)) : msg("social.unblock.failed");
        } else {
            var row = friends.menuFriends(owner).stream().filter(f ->
                e.row.equals(f.getId()) && e.id.toString().equals(f.getFriendUuid())).findFirst();
            if (row.isPresent()) {
                if (a.op == Op.STAR && friends.setMenuFavorite(row.get(), !e.starred)) result = msg("social.favorite.updated");
                if (a.op == Op.REMOVE && friends.removeFriendByUuid(owner, e.id))
                    result = ConfigTextDefaults.FRIEND_REMOVED_MESSAGE.player(messages, friends.getConfig().getFriendRemovedMessage(), row.get().getFriendName());
            }
        }
        friends.clearCache(owner);
        return result;
    }
}
