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
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

import static com.ultikits.ultitools.ui.layout.Node.*;

@Service
public class SocialMenus {
    private static final int SIZE = 8;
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
                    ? act(viewer, s, a, world, token) : done(null))
                .show(ui, viewer).result().whenComplete((ignored, error) -> latest.remove(owner, token));
        }, scheduler.entity(viewer)).whenComplete((ignored, error) -> {
            if (error != null) latest.remove(owner, token);
        });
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

    private Node<Action> button(String key, Op op, Entry e, Tone tone) {
        return Controls.button(label(key), new Action(op, e), tone).key(op + (e == null ? "" : "-" + e.key()));
    }

    private UiIntent<?> view(Player viewer, State s) {
        if (s.confirm) return Confirm.builder(label("remove")).addBody(name(s.selected))
            .yes(label("remove")).yesTone(Tone.DANGER).no(label("return")).build();
        if (s.selected != null) return detail(viewer, s);
        int count = s.rows.size();
        var config = friends.getConfig();
        var title = s.blocks ? msg("social.gui.blocklist.title", Arg.number("count", count))
            : ConfigTextDefaults.GUI_TITLE.title(messages, config.getGuiTitle(), count, config.getMaxFriends());
        var plain = Choice.<Action>builder(title).columns(1);
        var cards = new ArrayList<Node<Action>>();
        for (var e : s.rows.stream().skip((s.page - 1L) * SIZE).limit(SIZE).toList()) {
            boolean online = !e.blocked && Presence.find(viewer, e.id) != null;
            Text status = s.blocks ? date(e, true) : msg(online ? "social.status.online" : "social.status.offline");
            var caption = msg("social.gui.card", Arg.text("name", name(e)), Arg.text("status", status));
            plain.option(ChoiceOption.builder(new Action(Op.OPEN, e), name(e)).detail(status).tooltip(caption).build());
            Node<Action> secondary = s.blocks ? Node.<Action>text(status).overflow(Overflow.ELLIPSIS)
                : Badge.of(status, online ? Tone.SUCCESS : Tone.DEFAULT);
            cards.add(target(caption, new Action(Op.OPEN, e), row(3, icon(UiIcon.head(e.id), 16),
                fill(column(0, Node.<Action>text(name(e)).overflow(Overflow.ELLIPSIS), secondary))))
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
        Node<Action> footer = Controls.pages(s.page, s.pages(), p -> new Action(Op.PAGE, p, null));
        int pending = s.blocks ? 0 : friends.getPendingRequests(viewer.getUniqueId()).size();
        if (s.blocks || pending > 0) {
            plain.option(new Action(s.blocks ? Op.FRIENDS : Op.REQUESTS, null),
                s.blocks ? label("back") : msg("social.gui.requests", Arg.number("count", pending)));
            Node<Action> other = s.blocks ? button("back", Op.FRIENDS, null, Tone.DEFAULT)
                : Controls.button(msg("social.gui.requests", Arg.number("count", pending)), new Action(Op.REQUESTS, null)).key("requests");
            footer = row(2, fill(other), fill(footer));
        }
        var layout = Layout.<Action>builder(title).root(column(1, Node.<Action>text(info).overflow(Overflow.ELLIPSIS), body))
            .footer(footer);
        if (!cards.isEmpty() || s.blocks || pending > 0) layout.fallback(plain.build());
        return layout.build();
    }

    private Layout<Action> detail(Player viewer, State s) {
        Entry e = s.selected;
        var lines = new ArrayList<Node<Action>>();
        var plain = Choice.<Action>builder(name(e)).option(new Action(Op.BACK, e), label("return"));
        plain.addBody(date(e, s.blocks));
        lines.add(text(date(e, s.blocks)));
        var back = button("return", Op.BACK, e, Tone.DEFAULT);
        Node<Action> main;
        if (s.blocks) {
            if (e.reason != null && !e.reason.isEmpty()) {
                Text reason = msg("social.gui.block.reason", Arg.string("reason", e.reason));
                plain.addBody(reason);
                lines.add(target(reason, new Action(Op.OPEN, e), Node.<Action>text(reason).overflow(Overflow.ELLIPSIS)).hint(reason));
            }
            lines.add(text(label("unblock.hint")));
            plain.addBody(label("unblock.hint")).option(new Action(Op.UNBLOCK, e), label("unblock.action"));
            main = button("unblock.action", Op.UNBLOCK, e, Tone.PRIMARY);
        } else {
            Player target = e.blocked ? null : Presence.find(viewer, e.id);
            Text status = msg(target == null ? "social.status.offline" : "social.status.online");
            plain.addBody(status);
            lines.add(Badge.of(status));
            if (target != null) {
                Text world = msg("social.gui.world", Arg.string("world", target.getWorld().getName()));
                lines.add(target(world, new Action(Op.OPEN, e), Node.<Action>text(world).overflow(Overflow.ELLIPSIS)).hint(world));
                Text mode = msg("social.gui.mode", Arg.text("mode", msg("social.gamemode." +
                    target.getGameMode().name().toLowerCase(Locale.ROOT))));
                lines.add(text(mode));
                plain.addBody(world).addBody(mode);
            }
            lines.add(row(2, fill(button(e.starred ? "unfavorite" : "favorite.add", Op.STAR, e, Tone.DEFAULT)),
                fill(button("remove", Op.REMOVE, e, Tone.DANGER))));
            plain.option(new Action(Op.STAR, e), label(e.starred ? "unfavorite" : "favorite.add"))
                .option(new Action(Op.MSG, e), label("message"))
                .option(ChoiceOption.builder(new Action(Op.REMOVE, e), label("remove")).tone(Tone.DANGER).build());
            main = button("message", Op.MSG, e, Tone.PRIMARY);
            if (friends.getConfig().isTpToFriendEnabled()) {
                plain.option(new Action(Op.TP, e), label("teleport"));
                main = row(2, fill(main), fill(button("teleport", Op.TP, e, Tone.PRIMARY)));
            }
        }
        if (s.status != null) {
            lines.add(text(s.status));
            plain.addBody(s.status);
        }
        return Layout.<Action>builder(name(e)).fallback(plain.build()).root(column(3, lines)).footer(row(2, fill(back), fill(main).weight(2))).build();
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
                if (friends.getPendingRequests(owner).isEmpty()) yield done(s.select(null, false));
                scheduler.entity(viewer).runLater(1, () -> {
                    if (eligible(viewer, world) && !friends.getPendingRequests(owner).isEmpty())
                        viewer.performCommand("friend requests");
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
                    ? load(owner, s.blocks, s.page, change(owner, a)) : null)
                    .thenApplyAsync(feedback -> {
                        if (feedback == null || !valid(viewer, world, token)) return UiPage.end();
                        messages.send(viewer, feedback.status);
                        return UiPage.next(feedback);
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
        else if (!config.isTpToFriendEnabled()) return UiPage.next(s);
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
