package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.service.FriendService.Reply;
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
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.text.BreakIterator;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.stream.Collectors;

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

    private enum Op {
        OPEN, CANCEL, APPROVE, SHEET, PAGE, BACK, FRIENDS, REQUESTS, TP, MSG, SEND, ACCEPT, DENY, STAR, REMOVE, UNBLOCK
    }
    private enum Screen { FRIENDS, BLOCKS, REQUESTS }
    private record Action(Op op, int page, Entry entry, String text) {
        Action(Op op, int page, Entry entry) { this(op, page, entry, null); }
        Action(Op op, Entry entry) { this(op, 0, entry); }
    }
    /** A friend, a block or a request. For a request, the time is when it was sent and identifies it with the sender. */
    private record Entry(UUID id, String row, String name, String alias, boolean starred,
                         boolean blocked, String reason, long time) {
        String key() { return id + "-" + row; }
    }
    /** The same form object must stay in the state: a new one would drop what the player typed. */
    private record Draft(Form form, TextInput input) {}
    private record State(Screen screen, List<Entry> rows, int page, Entry selected, boolean confirm, Text status,
                         boolean good, int sheet, Draft draft) {
        State(Screen screen, List<Entry> rows, int page) {
            this(screen, rows, page, null, false, null, false, 1, null);
        }
        boolean blocks() { return screen == Screen.BLOCKS; }
        int pages() { return Math.max(1, Math.ceilDiv(rows.size(), SIZE)); }
        State select(Entry e, boolean ask) { return new State(screen, rows, page, e, ask, null, false, 1, null); }
        State say(Text text, boolean ok) { return new State(screen, rows, page, selected, confirm, text, ok, sheet, draft); }
        State turn(int next) { return new State(screen, rows, page, selected, false, null, false, next, null); }
        State write(Draft next) { return new State(screen, rows, page, selected, false, null, false, 1, next); }
        Optional<Entry> find(String key) { return rows.stream().filter(row -> row.key().equals(key)).findFirst(); }
    }

    /** One opened window. Only its newest one per player may act. */
    private static final class Visit {
        private volatile UiSession<Ack> session;
        /** The request on screen, which ends this window when it expires. Server thread only. */
        private String watched;
    }

    private final Map<UUID, Visit> latest = new ConcurrentHashMap<>();

    public void openFriends(Player viewer) { open(viewer, owner -> load(owner, Screen.FRIENDS, 1)); }
    public void openBlacklist(Player viewer) { open(viewer, owner -> load(owner, Screen.BLOCKS, 1)); }
    public void openRequests(Player viewer) { open(viewer, owner -> load(owner, Screen.REQUESTS, 1)); }

    /** Opens the request from this sender, or the list with the reason if there is none any more. */
    public void openRequest(Player viewer, String sender) {
        open(viewer, owner -> {
            var all = load(owner, Screen.REQUESTS, 1);
            return all.rows.stream().filter(row -> row.name.equalsIgnoreCase(sender)).findFirst()
                .map(row -> all.select(row, false)).orElseGet(() -> all.say(msg("social.request.expired"), false));
        });
    }

    private void open(Player viewer, Function<UUID, State> first) {
        var token = new Visit();
        var world = viewer.getWorld().getUID();
        var owner = viewer.getUniqueId();
        latest.put(owner, token);
        scheduler.async().supply(() -> first.apply(owner)).thenAcceptAsync(state -> {
            if (!valid(viewer, world, token)) {
                latest.remove(owner, token);
                return;
            }
            token.session = UiPage.of(state).<Action>view(s -> {
                watch(viewer, token, s);
                return view(viewer, s);
            })
                .onAsync((s, a) -> valid(viewer, world, token)
                    ? act(viewer, s, a, world, token).exceptionally(error -> {
                        report(viewer, error);
                        return UiPage.end();
                    }) : unavailable(viewer))
                .labels(UiPage.Labels.DEFAULT.withCancel(label("leave")))
                .show(ui, viewer);
            token.session.result().whenComplete((ignored, error) -> latest.remove(owner, token));
        }, scheduler.entity(viewer)).whenComplete((ignored, error) -> {
            if (error != null) {
                latest.remove(owner, token);
                report(viewer, error);
            }
        });
    }

    private void watch(Player viewer, Visit visit, State s) {
        Entry request = s.screen == Screen.REQUESTS ? s.selected : null;
        String key = request == null ? null : request.key();
        if (Objects.equals(key, visit.watched)) return;
        visit.watched = key;
        if (request != null) closeWhenExpired(viewer, visit, request);
    }

    private void closeWhenExpired(Player viewer, Visit visit, Entry request) {
        long ticks = Math.max(0, friends.requestMillisLeft(request.time)) / 50 + 1;
        scheduler.entity(viewer).runLater(ticks, () -> {
            if (latest.get(viewer.getUniqueId()) != visit || !request.key().equals(visit.watched)) return;
            if (friends.requestMillisLeft(request.time) >= 0) {
                closeWhenExpired(viewer, visit, request);
                return;
            }
            messages.send(viewer, msg("social.request.expired"));
            visit.session.close();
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

    private boolean valid(Player viewer, UUID world, Visit token) {
        return latest.get(viewer.getUniqueId()) == token && eligible(viewer, world);
    }

    private boolean eligible(Player viewer, UUID world) {
        return viewer.isOnline() && !viewer.isDead()
            && viewer.getWorld().getUID().equals(world) && viewer.hasPermission("ultisocial.use");
    }

    private State load(UUID owner, Screen screen, int page) {
        var rows = switch (screen) {
            case BLOCKS -> friends.menuBlocks(owner).stream().map(b ->
                new Entry(UUID.fromString(b.getBlockedUuid()), b.getId(), b.getBlockedName(), null,
                    false, true, b.getReason(), b.getCreatedTime())).toList();
            case REQUESTS -> friends.getPendingRequests(owner).stream().map(r ->
                new Entry(r.getSender(), Long.toString(r.getTimestamp()), r.getSenderName(), null,
                    false, false, null, r.getTimestamp())).toList();
            case FRIENDS -> {
                var blocked = friends.menuBlockedIds(owner);
                yield friends.menuFriends(owner).stream().map(f ->
                    new Entry(UUID.fromString(f.getFriendUuid()), f.getId(), f.getFriendName(), f.getNickname(),
                        f.isFavorite(), blocked.contains(f.getFriendUuid()), null, f.getCreatedTime())).toList();
            }
        };
        return new State(screen, rows, Math.min(page, Math.max(1, Math.ceilDiv(rows.size(), SIZE))));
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
        if (s.draft != null) return compose(viewer, s);
        if (s.confirm) return confirm(viewer, s.selected);
        if (s.selected != null) return switch (s.screen) {
            case FRIENDS -> profile(viewer, s);
            case BLOCKS -> block(viewer, s);
            case REQUESTS -> request(viewer, s);
        };
        boolean friendList = s.screen == Screen.FRIENDS;
        int count = s.rows.size();
        var config = friends.getConfig();
        var title = switch (s.screen) {
            case BLOCKS -> msg("social.gui.blocklist.title", Arg.number("count", count));
            case REQUESTS -> label("request.title");
            case FRIENDS -> ConfigTextDefaults.GUI_TITLE.title(messages, config.getGuiTitle(), count, config.getMaxFriends());
        };
        var heading = switch (s.screen) {
            case BLOCKS -> label("blocks");
            case REQUESTS -> title;
            case FRIENDS -> ConfigTextDefaults.GUI_TITLE.isBuiltIn(config.getGuiTitle())
                ? msg("social.gui.friends", Arg.number("count", count), Arg.number("max", config.getMaxFriends())) : panel(viewer, title);
        };
        var plain = Choice.<Action>builder(title).theme(Theme.DARK).columns(1);
        var cards = new ArrayList<Card>();
        var visible = new HashSet<UUID>();
        if (friendList) {
            for (var e : s.rows) {
                if (!e.blocked && Presence.find(viewer, e.id) != null) visible.add(e.id);
            }
        }
        for (var e : s.rows.stream().skip((s.page - 1L) * SIZE).limit(SIZE).toList()) {
            boolean online = visible.contains(e.id);
            Text status = switch (s.screen) {
                case BLOCKS -> date(e, true);
                case REQUESTS -> remaining(e);
                case FRIENDS -> msg(online ? "social.status.online" : "social.status.offline");
            };
            var caption = msg("social.gui.card", Arg.text("name", name(e, null)), Arg.text("status", status));
            plain.option(ChoiceOption.builder(new Action(Op.OPEN, e), name(e, viewer)).detail(dialog(viewer, status)).tooltip(caption).build());
            cards.add(new Card(e, displayName(e), caption, s.blocks() ? stamp(e) : status, online));
        }
        var empty = switch (s.screen) {
            case BLOCKS -> label("blocklist.empty.name");
            case REQUESTS -> msg("social.requests.empty");
            case FRIENDS -> msg("social.list.empty");
        };
        plain.addBody(s.status != null ? dialog(viewer, s.status) : msg("social.gui.page", Arg.number("page", s.page), Arg.number("total", s.pages())));
        if (cards.isEmpty()) plain.addBody(dialog(viewer, empty));
        if (s.page > 1) plain.option(new Action(Op.PAGE, s.page - 1, null), dialog(viewer, label("prev.page")));
        if (s.page < s.pages()) plain.option(new Action(Op.PAGE, s.page + 1, null), dialog(viewer, label("next.page")));
        int pending = friendList ? friends.getPendingRequests(viewer.getUniqueId()).size() : 0;
        if (!friendList) plain.option(new Action(Op.FRIENDS, null), dialog(viewer, label("back")));
        else if (pending > 0) plain.option(new Action(Op.REQUESTS, null), msg("social.gui.requests", Arg.number("count", pending)));
        var stats = switch (s.screen) {
            case BLOCKS -> msg("social.gui.block.count", Arg.number("count", count));
            case REQUESTS -> msg("social.gui.request.count", Arg.number("count", count));
            case FRIENDS -> msg("social.gui.onlinecount", Arg.number("count", visible.size()));
        };
        var fallback = cards.isEmpty() && friendList && pending == 0 ? null : plain.build();
        return CherryPanel.page(panel(viewer, title), fallback, scope -> {
            boolean single = cards.size() == 1;
            boolean footer = !friendList || pending > 0 || s.pages() > 1;
            int room = cards.size() <= 1 ? footer ? 108 : 90 : cards.size() <= 6 ? 144 : 162;
            int bar = cards.size() <= 1 ? 84 : 33 + Math.ceilDiv(cards.size(), 2) * 27;
            // Below 155 pixels the heads stay on the text rows. Four rows of cards leave no space for the bar.
            var result = bar > 114 ? List.<Text>of() : lines(scope, viewer, s.status, (122 - bar) / 8);
            int h = result.isEmpty() ? room : Math.max(room, bar + resultHeight(result.size()) + (footer ? 27 : 10));
            var p = new CherryPanel<Action>(scope, 288, h);
            p.header(heading, s.status != null && result.isEmpty() ? panel(viewer, s.status) : stats);
            if (!result.isEmpty()) p.result(bar, result, s.good ? GREEN : RED);
            if (cards.isEmpty()) {
                p.tile(0, 33, 288, 40, CARD);
                p.fit(8, 45, 272, panel(viewer, empty), BODY, MUTED, false);
            }
            for (int i = 0; i < cards.size(); i++) drawCard(p, cards.get(i), i, single, s.screen);
            if (!friendList) p.button(0, h-18, 135, label("back"), QUIET, "FRIENDS", new Action(Op.FRIENDS, null));
            if (pending > 0) p.button(0, h-18, 157, msg("social.gui.pending", Arg.number("count", pending)),
                MAIN, "requests", new Action(Op.REQUESTS, null));
            if (s.pages() > 1) pager(p, h-18, s.page, s.pages(), Op.PAGE);
            return p.canvas.build();
        });
    }

    private void drawCard(CherryPanel<Action> p, Card card, int i, boolean single, Screen screen) {
        Entry e = card.entry;
        boolean blocks = screen == Screen.BLOCKS, request = screen == Screen.REQUESTS;
        int w = single ? 288 : 142, h = single ? blocks ? 40 : 47 : 24;
        var c = new CherryPanel<Action>(p.scope, w, h);
        c.tile(0, 0, w, h, request || !single && card.online ? 0x332f45 : CARD);
        int y = single ? blocks ? 12 : 21 : 4;
        int x = single ? blocks ? 32 : 38 : 27;
        c.portrait(single ? blocks ? 13 : 17 : 10, Math.max(5, y), e.id);
        int width = single ? 146 : 96;
        FontSize font = single ? MEDIUM : BODY;
        if (p.scope.width(card.name, font, true) > width) font = SMALL;
        c.canvas.at(x, y, box(Style.builder().width(width).build(), Node.<Action>text(card.name).size(font)
            .color(single || card.online || blocks || request ? WHITE : MUTED).bold(true).overflow(Overflow.ELLIPSIS)));
        if (e.starred) c.star(single ? x + Math.min(width, p.scope.width(card.name, font, true)) + 6 : 128, y);
        int color = card.online ? GREEN : request ? GOLD : MUTED;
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
        p.tile(0, 32, 288, confirm ? 42 : 48, PURPLE);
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
        var plain = Choice.<Action>builder(e.alias == null ? name(e, viewer) : Text.plain(e.name)).theme(Theme.DARK).columns(2)
            .option(new Action(Op.BACK, e), label("return"));
        Text world = target == null ? null : Text.plain(target.getWorld().getName());
        Text mode = target == null ? null : msg("social.gamemode." +
            target.getGameMode().name().toLowerCase(Locale.ROOT));
        // At most three lines, so that every button is in view without scrolling.
        Text now = dialog(viewer, msg(target == null ? "social.status.offline" : "social.status.online"));
        if (target != null) now = joined(joined(now, msg("social.gui.world", Arg.string("world", target.getWorld().getName()))),
            msg("social.gui.mode", Arg.text("mode", mode)));
        plain.addBody(e.alias == null ? date(e, false) : joined(name(e, viewer), date(e, false))).addBody(now);
        // Blocked and hidden friends look offline here: the reason must not tell them apart.
        Text away = target == null ? label("message.offline") : null;
        if (s.status != null || away != null) plain.addBody(s.status != null ? dialog(viewer, s.status) : away);
        plain.option(new Action(Op.STAR, e), star);
        if (away == null) plain.option(new Action(Op.MSG, e), label("message"));
        plain.option(ChoiceOption.builder(new Action(Op.REMOVE, e), label("remove")).tone(Tone.DANGER).build());
        boolean tp = friends.getConfig().isTpToFriendEnabled();
        if (tp) plain.option(new Action(Op.TP, e), label("teleport"));
        return CherryPanel.page(displayName(e), plain.build(), scope -> {
            var notes = lines(scope, viewer, s.status != null ? s.status : away, 3);
            // Three lines just fit: from 155 pixels on, the header would move.
            int first = notes.isEmpty() ? 99 : Math.min(93 + resultHeight(notes.size()), 122), second = Math.min(first + 27, 141);
            var p = new CherryPanel<Action>(scope, 288, Math.max(144, second + 13));
            p.header(label("profile"), presence(scope, msg(target == null ? "social.status.offline" : "social.status.online")));
            identity(p, e, displayName(e), false);
            if (target != null) {
                var text = world;
                int width = Math.clamp(scope.width(text, MEDIUM, false), 1, 112);
                p.fit(276-width, 45, width, text, MEDIUM, WHITE, false);
                p.right(276, 63, 112, mode, BODY, MUTED);
            }
            if (!notes.isEmpty()) p.result(84, notes, s.status == null ? MUTED : s.good ? GREEN : RED);
            p.button(0, first, 93, star, FAVORITE, "STAR-" + e.key(), new Action(Op.STAR, e));
            p.button(98, first, 94, label("message"), QUIET, "MSG-" + e.key(), target == null ? null : new Action(Op.MSG, e));
            p.button(197, first, 91, label("remove"), REMOVE, "REMOVE-" + e.key(), new Action(Op.REMOVE, e));
            p.button(0, second, 93, label("return"), QUIET, "BACK-" + e.key(), new Action(Op.BACK, e));
            if (tp && target != null) p.button(98, second, 190, label("teleport"), MAIN, "TP-" + e.key(), new Action(Op.TP, e));
            return p.canvas.build();
        });
    }

    private Text joined(Text left, Text right) {
        return msg("social.gui.card", Arg.text("name", left), Arg.text("status", right));
    }

    /** The lines of a result bar. What does not fit stays in the last one, which shows it on hover. */
    private List<Text> lines(BuildScope scope, Player viewer, Text text, int limit) {
        if (text == null) return List.of();
        var lines = wrap(scope, scope.plain(panel(viewer, text)), SMALL, 272);
        if (lines.size() <= limit) return lines;
        var shown = new ArrayList<>(lines.subList(0, limit - 1));
        shown.add(Text.plain(lines.stream().skip(limit - 1L).map(scope::plain).collect(Collectors.joining(" "))));
        return shown;
    }

    /** What is left now. The page shows the value at the time it was drawn. */
    private Text remaining(Entry request) {
        return msg("social.gui.request.left", Arg.number("seconds",
            Math.max(0, Math.ceilDiv(friends.requestMillisLeft(request.time), 1000L))));
    }

    private Layout<Action> request(Player viewer, State s) {
        Entry e = s.selected;
        Text left = remaining(e), wish = label("request.wish");
        var plain = Choice.<Action>builder(label("request.title")).theme(Theme.DARK).columns(2)
            .addBody(Text.plain(e.name)).addBody(wish).addBody(left)
            .option(new Action(Op.DENY, e), label("request.deny")).option(new Action(Op.ACCEPT, e), label("request.accept"));
        if (s.status != null) plain.addBody(dialog(viewer, s.status));
        return CherryPanel.page(panel(viewer, label("request.title")), plain.build(), scope -> {
            // UltiTrade and UltiEssentials use the same coordinates. The framework moves a page down to put heads on a
            // text row: with the icon at 46 that is three pixels, which leaves six above the header.
            var notes = lines(scope, viewer, s.status, 5);
            int keys = notes.isEmpty() ? 88 : 84 + resultHeight(notes.size());
            var p = new CherryPanel<Action>(scope, 288, keys + 20);
            p.header(label("request.title"), left);
            p.tile(0, 29, 288, 47, PURPLE);
            p.framedHead(12, 42, e.id);
            p.fit(44, 43, 232, Text.plain(e.name), MEDIUM, WHITE, true);
            p.fit(44, 56, 232, panel(viewer, wish), SMALL, MUTED, false);
            if (!notes.isEmpty()) p.result(80, notes, RED);
            p.button(0, keys + 5, 141, label("request.deny"), QUIET, "DENY-" + e.key(), new Action(Op.DENY, e));
            p.button(147, keys + 5, 141, label("request.accept"), MAIN, "ACCEPT-" + e.key(), new Action(Op.ACCEPT, e));
            return p.canvas.build();
        });
    }

    private Draft draft(Player viewer, Entry e) {
        var input = TextInput.builder("message", panel(viewer, label("message.label")))
            .maxLength(FriendService.MAX_MESSAGE_LENGTH).build();
        // No rules on the form: they would reserve an empty strip above the header. SEND checks the text.
        return new Draft(Form.builder(panel(viewer, msg("social.gui.message.to", Arg.string("player", e.name)))).theme(Theme.DARK)
            .input(input).submit(panel(viewer, label("message.send"))).build(), input);
    }

    private Layout<Action> compose(Player viewer, State s) {
        Entry e = s.selected;
        Text presence = msg("social.status.online");
        Text back = panel(viewer, label("return"));
        UiComponent<Action> backFace = scope -> new CherryPanel<Action>(scope, 278, 15).face(278, 15, back, QUIET, false);
        var header = new UiComponent<Action>() {
            @Override public Node<Action> build(BuildScope scope) {
                var p = new CherryPanel<Action>(scope, 288, 63);
                p.header(label("message"), presence(scope, presence));
                p.tile(0, 33, 288, 30, PURPLE);
                p.portrait(16, 45, e.id);
                p.fit(34, 45, s.status == null ? 242 : 108, displayName(e), MEDIUM, WHITE, true);
                if (s.status != null) p.right(276, 45, 128, s.status, BODY, RED);
                return p.canvas.build();
            }

            @Override public Node<Action> buildPlain(BuildScope scope) {
                var who = Node.<Action>text(dialog(viewer, presence));
                return s.status == null ? who : Node.column(2, who, Node.text(s.status));
            }
        };
        return FormPage.<Action>of(s.draft.form, answer -> new Action(Op.SEND, 0, e, answer.get(s.draft.input)))
            .theme(Theme.DARK).noTitle().header(header, 63).below("CANCEL", target(back, new Action(Op.CANCEL, e), backFace))
            .style(LayoutPart.PLATE, (style, state) -> style.fill(INK).border(0x57647d))
            .style(LayoutPart.LEAVE, (style, state) -> leave(style))
            .style(FormPart.LABEL, (style, state) -> style.textColor(WHITE).fontSize(BODY))
            .style(FormPart.INPUT, (style, state) -> style.width(194).radius(1).fill(0x0e1321).border(0x8899b5).textColor(WHITE))
            .style(FormPart.SUBMIT, (style, state) -> style.fill(PINK).textColor(INK).radius(1).bold(true))
            .build();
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
            var lines = wrap(scope, scope.plain(readable), BODY, 271);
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

    private List<Text> wrap(BuildScope scope, String value, FontSize size, int limit) {
        var breaks = BreakIterator.getLineInstance(scope.locale());
        breaks.setText(value);
        var lines = new ArrayList<Text>();
        int start = 0, last = 0;
        for (int end = breaks.next(); end != BreakIterator.DONE; end = breaks.next()) {
            if (scope.width(Text.plain(value.substring(start, end).strip()), size, false) > limit) {
                if (last > start) lines.add(Text.plain(value.substring(start, last).strip()));
                start = last;
                // An unbroken token wider than the card must still be readable.
                for (int pos = start; pos < end;) {
                    int next = value.offsetByCodePoints(pos, 1);
                    if (scope.width(Text.plain(value.substring(start, next)), size, false) > limit) {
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

    private CompletionStage<Optional<State>> act(Player viewer, State s, Action a, UUID world, Visit token) {
        UUID owner = viewer.getUniqueId();
        if (s.confirm && (a.op != Op.APPROVE || !s.selected.equals(a.entry))) return done(s.select(s.selected, false));
        Entry e = a.entry;
        return switch (a.op) {
            case CANCEL -> done(s.select(s.selected, false));
            case SHEET -> done(s.turn(a.page));
            case OPEN -> s.selected != null ? done(s) : scheduler.async().supply(() -> {
                State fresh = load(owner, s.screen, s.page);
                var current = fresh.find(e.key());
                if (current.isEmpty() && s.screen == Screen.REQUESTS) return UiPage.next(fresh.say(msg("social.request.expired"), false));
                return UiPage.next(fresh.select(current.orElse(null), false));
            });
            case PAGE -> scheduler.async().supply(() -> UiPage.next(load(owner, s.screen, a.page)));
            case BACK -> scheduler.async().supply(() -> UiPage.next(load(owner, s.screen, s.page)));
            case FRIENDS -> scheduler.async().supply(() -> UiPage.next(load(owner, Screen.FRIENDS, 1)));
            case REQUESTS -> scheduler.async().supply(() -> UiPage.next(load(owner, Screen.REQUESTS, 1)));
            case ACCEPT, DENY -> answer(viewer, s, a, world, token);
            case MSG, SEND -> message(viewer, s, a, world, token);
            case TP -> scheduler.entity(viewer).supply(() -> valid(viewer, world, token))
                .thenCompose(ok -> ok ? scheduler.async().supply(() -> check(owner, e)) : CompletableFuture.completedFuture(null))
                .thenApplyAsync(result -> {
                    if (result == null || !valid(viewer, world, token)) return UiPage.end();
                    return teleport(viewer, s, e, result);
                }, scheduler.entity(viewer));
            case REMOVE -> done(s.select(e, true));
            case APPROVE, STAR, UNBLOCK -> {
                if (a.op == Op.APPROVE && !s.confirm) yield done(s);
                yield scheduler.serial("social-menu").supply(() -> latest.get(owner) == token
                    ? change(owner, a) : new Reply(false, label("changed")))
                    .thenComposeAsync(result -> {
                        if (viewer.isOnline()) messages.send(viewer, result.text());
                        if (!valid(viewer, world, token)) return done(null);
                        return scheduler.async().supply(() -> UiPage.next(load(owner, s.screen, s.page).say(result.text(), result.done())));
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

    /** Why this friend cannot be reached now, or {@code null}. */
    private Text refusal(Player viewer, Entry e, Access access) {
        var player = Arg.string("player", e.name);
        if (access == Access.BLOCKED) return ConfigTextDefaults.BLOCKED_MESSAGE.player(messages, friends.getConfig().getBlockedMessage(), e.name);
        if (access == Access.MISSING) return msg("social.not.friend", player);
        return Presence.find(viewer, e.id) == null ? msg("social.friend.not.online", player) : null;
    }

    private Optional<State> teleport(Player viewer, State s, Entry e, Access access) {
        Text feedback = refusal(viewer, e, access);
        if (feedback == null && !friends.getConfig().isTpToFriendEnabled()) feedback = msg("social.tp.disabled");
        if (feedback == null && !friends.canTeleport(viewer.getUniqueId())) {
            feedback = msg("social.tp.cooldown", Arg.number("seconds", friends.getRemainingCooldown(viewer.getUniqueId())));
            messages.send(viewer, feedback);
            return UiPage.next(s.select(e, false).say(feedback, false));
        }
        if (feedback == null) friends.teleportToFriend(viewer, Presence.find(viewer, e.id), e.name, teleportService);
        else messages.send(viewer, feedback);
        return UiPage.end();
    }

    private CompletionStage<Optional<State>> message(Player viewer, State s, Action a, UUID world, Visit token) {
        Entry e = a.entry;
        UUID owner = viewer.getUniqueId();
        boolean send = a.op == Op.SEND;
        if (send && FriendService.messageBody(a.text).isEmpty()) return done(s.say(label("message.empty"), false));
        return scheduler.async().supply(() -> check(owner, e)).thenComposeAsync(access -> {
            // Closing the window after Send does not take the message back.
            if (send ? !eligible(viewer, world) : !valid(viewer, world, token)) return send ? unavailable(viewer) : done(null);
            Text refusal = refusal(viewer, e, access);
            if (refusal == null && !send) return done(s.write(draft(viewer, e)));
            Reply reply = refusal == null ? friends.sendPrivateMessage(viewer, e.id, e.name, a.text) : new Reply(false, refusal);
            messages.send(viewer, reply.text());
            Text shown = reply.done() ? msg("social.gui.message.sent", Arg.string("player", e.name)) : reply.text();
            return scheduler.async().supply(() -> {
                State fresh = load(owner, Screen.FRIENDS, s.page);
                return UiPage.next(fresh.select(fresh.find(e.key()).orElse(null), false).say(shown, reply.done()));
            });
        }, scheduler.entity(viewer));
    }

    private CompletionStage<Optional<State>> answer(Player viewer, State s, Action a, UUID world, Visit token) {
        Entry e = a.entry;
        UUID owner = viewer.getUniqueId();
        // The answer reports an expired request itself. A page that shows the request again watches it again.
        token.watched = null;
        Player sender = Bukkit.getPlayer(e.id);
        return scheduler.serial("social-menu").supply(() -> latest.get(owner) == token
                ? friends.answerRequest(viewer, sender, e.id, e.time, a.op == Op.ACCEPT) : new Reply(false, label("changed")))
            .thenComposeAsync(reply -> {
                if (viewer.isOnline()) messages.send(viewer, reply.text());
                if (!valid(viewer, world, token)) return done(null);
                return scheduler.async().supply(() -> {
                    State rest = load(owner, Screen.REQUESTS, s.page);
                    var open = rest.find(e.key());
                    if (!reply.done() && open.isPresent()) return UiPage.next(rest.select(open.get(), false).say(reply.text(), false));
                    return UiPage.next((rest.rows.isEmpty() ? load(owner, Screen.FRIENDS, 1) : rest).say(reply.text(), reply.done()));
                });
            }, scheduler.entity(viewer));
    }

    private Reply change(UUID owner, Action a) {
        Entry e = a.entry;
        var result = new Reply(false, label("changed"));
        if (a.op == Op.UNBLOCK) {
            boolean present = friends.menuBlocks(owner).stream().anyMatch(b ->
                Objects.equals(e.row, b.getId()) && e.id.toString().equals(b.getBlockedUuid()));
            boolean done = present && friends.removeFromBlacklist(owner, e.id);
            result = new Reply(done, done ? msg("social.player.unblocked", Arg.string("player", e.name)) : msg("social.unblock.failed"));
        } else {
            var row = friends.menuFriends(owner).stream().filter(f ->
                e.row.equals(f.getId()) && e.id.toString().equals(f.getFriendUuid())).findFirst();
            if (row.isPresent()) {
                if (a.op == Op.STAR && friends.setMenuFavorite(row.get(), !e.starred)) result = new Reply(true, msg("social.favorite.updated"));
                if (a.op == Op.APPROVE && friends.removeFriendByUuid(owner, e.id))
                    result = new Reply(true, ConfigTextDefaults.FRIEND_REMOVED_MESSAGE.player(messages,
                        friends.getConfig().getFriendRemovedMessage(), row.get().getFriendName()));
            }
        }
        friends.clearCache(owner);
        return result;
    }
}
