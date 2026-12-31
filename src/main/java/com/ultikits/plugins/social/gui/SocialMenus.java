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
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

import java.text.BreakIterator;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

import static com.ultikits.ultitools.ui.layout.Node.*;
import static com.ultikits.ultitools.ui.layout.FontSize.*;
import static com.ultikits.plugins.social.gui.CherryPanel.*;
import static com.ultikits.plugins.social.gui.CherryPanel.Kind.*;

@Service
public class SocialMenus {
    private static final int SIZE = 8;
    @Autowired private UltiToolsPlugin plugin;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    @Autowired private UiService ui;
    @Autowired private Scheduler scheduler;
    @Autowired(required = false) private TeleportService teleportService;

    private enum Op { OPEN, CANCEL, APPROVE, SHEET, PAGE, BACK, FRIENDS, REQUESTS, TP, MSG, STAR, REMOVE, UNBLOCK }
    private record Action(Op op, int page, Entry entry) {
        Action(Op op, Entry entry) { this(op, 0, entry); }
    }
    private record Entry(UUID id, String row, String name, String alias, boolean starred,
                         boolean blocked, String reason, long time) {
        String key() { return id + "-" + row; }
    }
    private record State(boolean blocks, List<Entry> rows, int page, Entry selected, boolean confirm, Text status, int sheet) {
        State(boolean blocks, List<Entry> rows, int page, Entry selected, boolean confirm, Text status) {
            this(blocks, rows, page, selected, confirm, status, 1);
        }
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
            UiPage.of(state).<Action>view(s -> view(viewer, s))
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
    // Compare the complete localized label, including style, before recoloring a shared default.
    Text dialog(Player viewer, Text source) {
        if (!(source instanceof Text.Translated key)) return source;
        var reference = messages.key("social.default." + key.key().path().substring("social.".length()));
        // Check catalogue membership independently of the viewer’s fallback language.
        if (!messages.isDefined(reference, Locale.ENGLISH)) return source;
        var rendered = messages.render(source, viewer);
        if (!rendered.equals(messages.render(Text.of(reference, key.args()), viewer))) return source;
        return Text.literal(rendered.color(NamedTextColor.WHITE));
    }

    private Text name(Entry e, Player dialogViewer) {
        var player = Arg.string("player", e.name);
        Text star = label("favorite.star");
        Text nickname = msg("social.gui.nickname", player);
        if (dialogViewer != null) {
            if (e.starred) star = dialog(dialogViewer, star);
            if (e.alias != null) nickname = dialog(dialogViewer, nickname);
        }
        return msg("social.gui.friend.name", Arg.string("player", e.alias == null ? e.name : e.alias),
            Arg.text("favorite", e.starred ? star : Text.plain("")),
            Arg.text("nickname", e.alias == null ? Text.plain("") : nickname));
    }
    private Text date(Entry e, boolean blocks) {
        String pattern = blocks ? "yyyy-MM-dd HH:mm" : "yyyy-MM-dd";
        return msg(blocks ? "social.gui.blocked.time" : "social.gui.added.time",
            Arg.string("time", new SimpleDateFormat(pattern).format(new Date(e.time))));
    }

    private Text panel(Player viewer, Text source) {
        String value = PlainTextComponentSerializer.plainText().serialize(messages.render(source, viewer));
        return Text.plain(clean(value));
    }

    private record Card(Entry entry, Text name, Text hint, Text status, boolean online) {}

    private Text displayName(Entry e) {
        return Text.plain(e.alias == null ? e.name : clean(e.alias) + " (" + e.name + ")");
    }

    private Text presence(BuildScope scope, Text status) {
        return Text.plain(clean(scope.plain(status)).replaceFirst("^[\u25cf\u25cb]\\s*", ""));
    }

    private Layout<Action> view(Player viewer, State s) {
        if (s.confirm) return confirm(viewer, s.selected);
        if (s.selected != null) return s.blocks ? block(viewer, s) : profile(viewer, s);
        int count = s.rows.size();
        var config = friends.getConfig();
        var title = s.blocks ? msg("social.gui.blocklist.title", Arg.number("count", count))
            : ConfigTextDefaults.GUI_TITLE.title(messages, config.getGuiTitle(), count, config.getMaxFriends());
        var heading = s.blocks ? label("blocks") : ConfigTextDefaults.GUI_TITLE.isBuiltIn(config.getGuiTitle())
            ? msg("social.gui.friends", Arg.number("count", count), Arg.number("max", config.getMaxFriends())) : panel(viewer, title);
        var plain = Choice.<Action>builder(title).theme(Theme.DARK).columns(1);
        var cards = new ArrayList<Card>();
        var visible = new HashSet<UUID>();
        if (!s.blocks) {
            for (var e : s.rows) {
                if (!e.blocked && Presence.find(viewer, e.id) != null) visible.add(e.id);
            }
        }
        for (var e : s.rows.stream().skip((s.page - 1L) * SIZE).limit(SIZE).toList()) {
            boolean online = visible.contains(e.id);
            Text status = s.blocks ? date(e, true) : msg(online ? "social.status.online" : "social.status.offline");
            var caption = msg("social.gui.card", Arg.text("name", name(e, null)), Arg.text("status", status));
            plain.option(ChoiceOption.builder(new Action(Op.OPEN, e), name(e, viewer)).detail(dialog(viewer, status)).tooltip(caption).build());
            cards.add(new Card(e, displayName(e), caption, s.blocks ? stamp(e) : status, online));
        }
        var empty = s.blocks ? label("blocklist.empty.name") : msg("social.list.empty");
        plain.addBody(s.status != null ? dialog(viewer, s.status) : msg("social.gui.page", Arg.number("page", s.page), Arg.number("total", s.pages())));
        if (cards.isEmpty()) plain.addBody(dialog(viewer, empty));
        if (s.page > 1) plain.option(new Action(Op.PAGE, s.page - 1, null), dialog(viewer, label("prev.page")));
        if (s.page < s.pages()) plain.option(new Action(Op.PAGE, s.page + 1, null), dialog(viewer, label("next.page")));
        int pending = s.blocks ? 0 : friends.getPendingRequests(viewer.getUniqueId()).size();
        if (s.blocks || pending > 0) plain.option(new Action(s.blocks ? Op.FRIENDS : Op.REQUESTS, null),
            s.blocks ? dialog(viewer, label("back")) : msg("social.gui.requests", Arg.number("count", pending)));
        var stats = msg(s.blocks ? "social.gui.block.count" : "social.gui.onlinecount",
            Arg.number("count", s.blocks ? count : visible.size()));
        var info = s.status == null ? stats : panel(viewer, s.status);
        var fallback = cards.isEmpty() && !s.blocks && pending == 0 ? null : plain.build();
        return CherryPanel.page(panel(viewer, title), fallback, scope -> {
            boolean single = cards.size() == 1;
            boolean footer = s.blocks || pending > 0 || s.pages() > 1;
            int h = cards.size() <= 1 ? footer ? 108 : 90 : cards.size() <= 6 ? 144 : 162;
            var p = new CherryPanel<Action>(scope, 288, h);
            boolean longResult = scope.width(info, BODY, false) + scope.width(heading, TITLE, true) > 248 && s.status != null;
            p.header(longResult ? Text.plain("") : heading, longResult ? Text.plain("") : info);
            if (longResult) p.fit(27, 9, 254, info, SMALL, WHITE, false);
            if (cards.isEmpty()) {
                p.tile(0, 33, 288, 40, CARD);
                p.fit(8, 45, 272, panel(viewer, empty), BODY, MUTED, false);
            }
            for (int i = 0; i < cards.size(); i++) drawCard(p, cards.get(i), i, single, s.blocks);
            if (s.blocks) p.button(0, h-18, 135, label("back"), QUIET, "FRIENDS", new Action(Op.FRIENDS, null));
            if (pending > 0) p.button(0, h-18, 157, msg("social.gui.pending", Arg.number("count", pending)),
                MAIN, "requests", new Action(Op.REQUESTS, null));
            if (s.pages() > 1) pager(p, h-18, s.page, s.pages(), Op.PAGE);
            return p.canvas.build();
        });
    }

    private void drawCard(CherryPanel<Action> p, Card card, int i, boolean single, boolean blocks) {
        Entry e = card.entry;
        int w = single ? 288 : 142, h = single ? blocks ? 40 : 47 : 24;
        var c = new CherryPanel<Action>(p.scope, w, h);
        c.tile(0, 0, w, h, !single && card.online ? 0x332f45 : CARD);
        int y = single ? blocks ? 12 : 21 : 4;
        int x = single ? blocks ? 32 : 38 : 27;
        c.portrait(single ? blocks ? 13 : 17 : 10, Math.max(5, y), e.id);
        int width = single ? 146 : 96;
        FontSize font = single ? MEDIUM : BODY;
        if (p.scope.width(card.name, font, true) > width) font = SMALL;
        c.canvas.at(x, y, box(Style.builder().width(width).build(), Node.<Action>text(card.name).size(font)
            .color(single || card.online || blocks ? WHITE : MUTED).bold(true).overflow(Overflow.ELLIPSIS)));
        if (e.starred) c.star(single ? x + Math.min(width, p.scope.width(card.name, font, true)) + 6 : 128, y);
        int color = card.online ? GREEN : MUTED;
        Text status = blocks ? card.status : presence(p.scope, card.status);
        if (single) {
            int available = 262 - x - Math.min(width, p.scope.width(card.name, font, true)) - (e.starred ? 18 : 6);
            int length = Math.clamp(p.scope.width(status, BODY, false), 1, available);
            c.canvas.at(262-length, y, c.bounded(length, status, BODY, color, false, false));
            c.arrow(273, y+2, true, PINK);
        } else {
            c.canvas.at(x, y+9, c.bounded(109, status, SMALL, color, false, false));
            if (card.online) c.rect(5, y+11, 3, 2, GREEN);
        }
        p.canvas.at(i%2*146, single ? 33 : 32+i/2*27, target(card.name, new Action(Op.OPEN, e), c.canvas.build())
            .key("open-" + e.key()).hint(card.hint));
    }

    private void pager(CherryPanel<Action> p, int y, int page, int pages, Op op) {
        p.pageKey(y, false, label("prev.page"), page > 1 ? new Action(op, page-1, null) : null);
        p.pageKey(y, true, label("next.page"), page < pages ? new Action(op, page+1, null) : null);
        Text count = Text.plain(page + "/" + pages);
        p.fit(235 - Math.min(48, p.scope.width(count, SMALL, false))/2, y, 48, count, SMALL, MUTED, false);
    }

    private Text stamp(Entry e) {
        return Text.plain(new SimpleDateFormat("yyyy-MM-dd  HH:mm").format(new Date(e.time)));
    }

    private void identity(CherryPanel<Action> p, Entry e, Text who, boolean confirm) {
        p.tile(0, 32, 288, confirm ? 42 : 48, 0x352e44);
        p.portrait(16, 45, e.id);
        var size = p.scope.width(who, TITLE, true) > 123 ? SMALL : TITLE;
        p.fit(34, 45, confirm ? 242 : 123, who, size, WHITE, true);
        p.fit(34, 63, 126, p.caption(msg("social.gui.since", Arg.string("time",
            new SimpleDateFormat("yyyy-MM-dd").format(new Date(e.time))))), SMALL, MUTED, false);
    }

    private Layout<Action> confirm(Player viewer, Entry e) {
        var title = panel(viewer, label("removal.ask"));
        var plain = Choice.<Action>builder(label("remove")).theme(Theme.DARK).columns(1)
            .addBody(panel(viewer, name(e, null))).addBody(label("removal.effect"))
            .option(new Action(Op.CANCEL, e), label("return"))
            .option(ChoiceOption.builder(new Action(Op.APPROVE, e), label("remove")).tone(Tone.DANGER).build()).build();
        return CherryPanel.page(title, plain, scope -> {
            var p = new CherryPanel<Action>(scope, 288, 108);
            p.header(title, Text.plain(""));
            identity(p, e, Text.plain(e.name), true);
            p.right(277, scope.width(Text.plain(e.name), TITLE, true) > 123 ? 63 : 45, 114, label("removal.effect"), BODY, RED);
            p.button(0, 90, 141, label("cancel"), QUIET, "CANCEL-" + e.key(), new Action(Op.CANCEL, e));
            p.button(147, 90, 141, label("remove"), CONFIRM, "confirm-" + e.key(), new Action(Op.APPROVE, e));
            return p.canvas.build();
        });
    }

    private Layout<Action> profile(Player viewer, State s) {
        Entry e = s.selected;
        Player target = e.blocked ? null : Presence.find(viewer, e.id);
        var star = label(e.starred ? "unfavorite" : "favorite.add");
        var plain = Choice.<Action>builder(e.alias == null ? name(e, viewer) : Text.plain(e.name)).theme(Theme.DARK)
            .option(new Action(Op.BACK, e), label("return"));
        if (e.alias != null) plain.addBody(name(e, viewer));
        plain.addBody(date(e, false)).addBody(dialog(viewer, msg(target == null ? "social.status.offline" : "social.status.online")));
        Text world = target == null ? null : Text.plain(target.getWorld().getName());
        Text mode = target == null ? null : msg("social.gamemode." +
            target.getGameMode().name().toLowerCase(Locale.ROOT));
        if (target != null) plain.addBody(msg("social.gui.world", Arg.string("world", target.getWorld().getName())))
            .addBody(msg("social.gui.mode", Arg.text("mode", mode)));
        plain.option(new Action(Op.STAR, e), star).option(new Action(Op.MSG, e), label("message"))
            .option(ChoiceOption.builder(new Action(Op.REMOVE, e), label("remove")).tone(Tone.DANGER).build());
        boolean tp = friends.getConfig().isTpToFriendEnabled();
        if (tp) plain.option(new Action(Op.TP, e), label("teleport"));
        if (s.status != null) plain.addBody(dialog(viewer, s.status));
        return CherryPanel.page(displayName(e), plain.build(), scope -> {
            var p = new CherryPanel<Action>(scope, 288, 144);
            p.header(label("profile"), presence(scope, msg(target == null ? "social.status.offline" : "social.status.online")));
            identity(p, e, displayName(e), false);
            if (target != null) {
                var text = world;
                int width = Math.clamp(scope.width(text, MEDIUM, false), 1, 112);
                p.fit(276-width, 45, width, text, MEDIUM, WHITE, false);
                p.right(276, 63, 112, mode, BODY, MUTED);
            }
            if (s.status != null) p.fit(4, 81, 280, panel(viewer, s.status), SMALL, RED, false);
            p.button(0, 99, 93, star, FAVORITE, "STAR-" + e.key(), new Action(Op.STAR, e));
            p.button(98, 99, 94, label("message"), QUIET, "MSG-" + e.key(), new Action(Op.MSG, e));
            p.button(197, 99, 91, label("remove"), REMOVE, "REMOVE-" + e.key(), new Action(Op.REMOVE, e));
            p.button(0, 126, 93, label("return"), QUIET, "BACK-" + e.key(), new Action(Op.BACK, e));
            if (tp && target != null) p.button(98, 126, 190, label("teleport"), MAIN, "TP-" + e.key(), new Action(Op.TP, e));
            return p.canvas.build();
        });
    }

    private Layout<Action> block(Player viewer, State s) {
        Entry e = s.selected;
        var plain = Choice.<Action>builder(name(e, viewer)).theme(Theme.DARK).option(new Action(Op.BACK, e), label("return"))
            .addBody(dialog(viewer, date(e, true)));
        boolean provided = e.reason != null && !e.reason.isBlank();
        Text reason = provided ? msg("social.gui.block.reason", Arg.string("reason", e.reason)) : label("no.reason");
        if (provided) plain.addBody(reason);
        plain.addBody(label("unblock.hint")).option(new Action(Op.UNBLOCK, e), label("unblock.action"));
        return CherryPanel.page(displayName(e), plain.build(), scope -> {
            var p = new CherryPanel<Action>(scope, 288, 153);
            p.header(label("block.details"), stamp(e));
            p.portrait(11, 36, e.id);
            p.fit(30, 36, 145, displayName(e), MEDIUM, WHITE, true);
            Text readable = panel(viewer, provided ? Text.plain(e.reason) : reason);
            var lines = wrap(scope, scope.plain(readable));
            int total = Math.max(1, Math.ceilDiv(lines.size(), 5));
            int page = Math.min(s.sheet, total);
            if (total > 1) pager(p, 36, page, total, Op.SHEET);
            else p.right(281, 36, 100, label("reason"), BODY, MUTED);
            var body = new CherryPanel<Action>(scope, 288, 52);
            body.tile(0, 0, 288, 52, CARD);
            int i = 0;
            for (var line : lines.stream().skip((page-1L)*5).limit(5).toList()) {
                body.label(9, 4+i++*(lines.size() <= 3 ? 18 : 9), line, BODY, WHITE, false);
            }
            p.canvas.at(0, 50, hover(readable, reason, body.canvas.build()));
            p.fit(5, 108, 278, p.caption(label("again")), BODY, MUTED, false);
            p.button(0, 135, 105, label("return"), QUIET, "BACK-" + e.key(), new Action(Op.BACK, e));
            p.button(110, 135, 178, label("unblock.action"), MAIN, "UNBLOCK-" + e.key(), new Action(Op.UNBLOCK, e));
            return p.canvas.build();
        });
    }

    private List<Text> wrap(BuildScope scope, String value) {
        var breaks = BreakIterator.getLineInstance(scope.locale());
        breaks.setText(value);
        var lines = new ArrayList<Text>();
        int start = 0, last = 0;
        for (int end = breaks.next(); end != BreakIterator.DONE; end = breaks.next()) {
            if (scope.width(Text.plain(value.substring(start, end).strip()), BODY, false) > 271) {
                if (last > start) lines.add(Text.plain(value.substring(start, last).strip()));
                start = last;
                // An unbroken token wider than the card must still be readable.
                for (int pos = start; pos < end;) {
                    int next = value.offsetByCodePoints(pos, 1);
                    if (scope.width(Text.plain(value.substring(start, next)), BODY, false) > 271) {
                        lines.add(Text.plain(value.substring(start, pos)));
                        start = pos;
                    }
                    pos = next;
                }
            }
            last = end;
        }
        if (start < value.length()) lines.add(Text.plain(value.substring(start).strip()));
        return lines;
    }

    private static CompletionStage<Optional<State>> done(State s) {
        return CompletableFuture.completedFuture(Optional.ofNullable(s));
    }

    private CompletionStage<Optional<State>> act(Player viewer, State s, Action a, UUID world, Object token) {
        UUID owner = viewer.getUniqueId();
        if (s.confirm && (a.op != Op.APPROVE || !s.selected.equals(a.entry))) return done(s.select(s.selected, false));
        Entry e = a.entry;
        return switch (a.op) {
            case CANCEL -> done(s.select(s.selected, false));
            case SHEET -> done(new State(true, s.rows, s.page, s.selected, false, null, a.page));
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
            case REMOVE -> done(s.select(e, true));
            case APPROVE, STAR, UNBLOCK -> {
                if (a.op == Op.APPROVE && !s.confirm) yield done(s);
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
                if (a.op == Op.APPROVE && friends.removeFriendByUuid(owner, e.id))
                    result = ConfigTextDefaults.FRIEND_REMOVED_MESSAGE.player(messages, friends.getConfig().getFriendRemovedMessage(), row.get().getFriendName());
            }
        }
        friends.clearCache(owner);
        return result;
    }
}
