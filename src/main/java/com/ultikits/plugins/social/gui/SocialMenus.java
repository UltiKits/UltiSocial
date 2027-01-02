package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.service.FriendService.BlockReply;
import com.ultikits.plugins.social.service.FriendService.MessageReply;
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
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.text.BreakIterator;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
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
        OPEN, CANCEL, APPROVE, SHEET, PAGE, BACK, FRIENDS, REQUESTS, TP, MSG, SEND, ACCEPT, DENY, STAR, REMOVE, UNBLOCK,
        ADD, BLOCK, BLOCKS, PICK, TYPE
    }
    /** ADD and PICK list online players: to send a request, or to block somebody. */
    private enum Screen {
        FRIENDS, BLOCKS, REQUESTS, ADD, PICK;
        boolean people() { return this == ADD || this == PICK; }
    }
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
    /** What the confirmation is about, REMOVE or BLOCK, and whether the player is a friend now. */
    private record Ask(Op op, boolean friend) {}
    private record State(Screen screen, List<Entry> rows, int page, Entry selected, Ask ask, Text status,
                         boolean good, int sheet, Draft draft) {
        State(Screen screen, List<Entry> rows, int page) {
            this(screen, rows, page, null, null, null, false, 1, null);
        }
        boolean blocks() { return screen == Screen.BLOCKS; }
        int pages() { return Math.max(1, Math.ceilDiv(rows.size(), SIZE)); }
        State select(Entry e) { return confirm(e, null); }
        State confirm(Entry e, Ask ask) { return new State(screen, rows, page, e, ask, null, false, 1, null); }
        State say(Text text, boolean ok) { return new State(screen, rows, page, selected, ask, text, ok, sheet, draft); }
        State turn(int next) { return new State(screen, rows, page, selected, null, null, false, next, null); }
        State write(Draft next) { return new State(screen, rows, page, selected, null, null, false, 1, next); }
        Optional<Entry> find(String key) { return rows.stream().filter(row -> row.key().equals(key)).findFirst(); }
    }

    /** One opened window. Only its newest one per player may act. */
    private static final class Visit {
        private volatile UiSession<Ack> session;
        /** The request on screen, which ends this window when it expires. Server thread only. */
        private String watched;
    }

    private final Map<UUID, Visit> latest = new ConcurrentHashMap<>();
    /** Players whose form is running {@code /friend msg} right now, with the place for its answer. */
    private final Map<UUID, AtomicReference<MessageReply>> sending = new ConcurrentHashMap<>();

    public void openFriends(Player viewer) { open(viewer, owner -> load(owner, Screen.FRIENDS, 1)); }
    public void openBlacklist(Player viewer) { open(viewer, owner -> load(owner, Screen.BLOCKS, 1)); }
    public void openRequests(Player viewer) { open(viewer, owner -> load(owner, Screen.REQUESTS, 1)); }

    /** Opens the request from this sender, or the list with the reason if there is none any more. */
    public void openRequest(Player viewer, String sender) {
        open(viewer, owner -> {
            var all = load(owner, Screen.REQUESTS, 1);
            return all.rows.stream().filter(row -> row.name.equalsIgnoreCase(sender)).findFirst()
                .map(row -> all.select(row)).orElseGet(() -> all.say(msg("social.request.expired"), false));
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
            case ADD, PICK -> throw new IllegalArgumentException("Use people()");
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
        if (s.draft != null) return s.screen.people() ? typeName(viewer, s) : compose(viewer, s);
        if (s.ask != null) return s.ask.op == Op.BLOCK ? confirmBlock(viewer, s) : confirm(viewer, s.selected);
        if (s.selected != null) return switch (s.screen) {
            case FRIENDS -> profile(viewer, s);
            case BLOCKS -> block(viewer, s);
            case REQUESTS -> request(viewer, s);
            case ADD, PICK -> throw new IllegalStateException("A player is only selected to confirm");
        };
        boolean friendList = s.screen == Screen.FRIENDS, people = s.screen.people();
        int count = s.rows.size();
        var config = friends.getConfig();
        var title = switch (s.screen) {
            case BLOCKS -> msg("social.gui.blocklist.title", Arg.number("count", count));
            case REQUESTS -> label("request.title");
            case ADD -> label("add.title");
            case PICK -> label("pick.title");
            case FRIENDS -> ConfigTextDefaults.GUI_TITLE.title(messages, config.getGuiTitle(), count, config.getMaxFriends());
        };
        var heading = switch (s.screen) {
            case BLOCKS -> label("blocks");
            case REQUESTS, ADD, PICK -> title;
            case FRIENDS -> ConfigTextDefaults.GUI_TITLE.isBuiltIn(config.getGuiTitle())
                ? msg("social.gui.friends", Arg.number("count", count), Arg.number("max", config.getMaxFriends())) : panel(viewer, title);
        };
        var plain = Choice.<Action>builder(title).theme(Theme.DARK).columns(people ? 2 : 1);
        var cards = new ArrayList<Card>();
        var visible = new HashSet<UUID>();
        if (friendList) {
            for (var e : s.rows) {
                if (!e.blocked && Presence.find(viewer, e.id) != null) visible.add(e.id);
            }
        }
        for (var e : s.rows.stream().skip((s.page - 1L) * SIZE).limit(SIZE).toList()) {
            boolean online = people || visible.contains(e.id);
            Text status = switch (s.screen) {
                case BLOCKS -> date(e, true);
                case REQUESTS -> remaining(e);
                case FRIENDS, ADD, PICK -> msg(online ? "social.status.online" : "social.status.offline");
            };
            var caption = msg("social.gui.card", Arg.text("name", name(e, null)), Arg.text("status", status));
            plain.option(ChoiceOption.builder(new Action(Op.OPEN, e), name(e, viewer)).detail(dialog(viewer, status)).tooltip(caption).build());
            cards.add(new Card(e, displayName(e), caption, s.blocks() ? stamp(e) : status, online));
        }
        var empty = switch (s.screen) {
            case BLOCKS -> label("blocklist.empty.name");
            case REQUESTS -> msg("social.requests.empty");
            case FRIENDS -> msg("social.list.empty");
            case ADD, PICK -> label("people.empty");
        };
        plain.addBody(s.status != null ? dialog(viewer, s.status) : msg("social.gui.page", Arg.number("page", s.page), Arg.number("total", s.pages())));
        if (cards.isEmpty()) plain.addBody(dialog(viewer, empty));
        if (s.page > 1) plain.option(new Action(Op.PAGE, s.page - 1, null), dialog(viewer, label("prev.page")));
        if (s.page < s.pages()) plain.option(new Action(Op.PAGE, s.page + 1, null), dialog(viewer, label("next.page")));
        int pending = friendList ? friends.getPendingRequests(viewer.getUniqueId()).size() : 0;
        if (pending > 0) plain.option(new Action(Op.REQUESTS, null), msg("social.gui.requests", Arg.number("count", pending)));
        switch (s.screen) {
            case FRIENDS -> plain.option(new Action(Op.ADD, null), label("add.title"));
            case REQUESTS -> plain.option(new Action(Op.FRIENDS, null), dialog(viewer, label("back")));
            case BLOCKS -> plain.option(new Action(Op.FRIENDS, null), dialog(viewer, label("back")))
                .option(new Action(Op.PICK, null), label("pick.title"));
            case ADD, PICK -> plain.option(new Action(s.screen == Screen.ADD ? Op.FRIENDS : Op.BLOCKS, null), label("return"))
                .option(new Action(Op.TYPE, null), label("name.type"));
        }
        var stats = switch (s.screen) {
            case BLOCKS -> msg("social.gui.block.count", Arg.number("count", count));
            case REQUESTS -> msg("social.gui.request.count", Arg.number("count", count));
            case FRIENDS -> msg("social.gui.onlinecount", Arg.number("count", visible.size()));
            case ADD, PICK -> msg("social.gui.onlinecount", Arg.number("count", count));
        };
        return CherryPanel.page(panel(viewer, title), plain.build(), scope -> {
            boolean single = cards.size() == 1;
            int room = cards.size() <= 1 ? 108 : cards.size() <= 6 ? 144 : 162;
            int bar = cards.size() <= 1 ? 84 : 33 + Math.ceilDiv(cards.size(), 2) * 27;
            // Below 155 pixels the heads stay on the text rows. Four rows of cards leave no space for the bar.
            var result = bar > 114 ? List.<Text>of() : lines(scope, viewer, s.status, (122 - bar) / 8);
            int h = result.isEmpty() ? room : Math.max(room, bar + resultHeight(result.size()) + 27);
            var p = new CherryPanel<Action>(scope, 288, h);
            p.header(heading, s.status != null && result.isEmpty() ? panel(viewer, s.status) : stats);
            if (!result.isEmpty()) p.result(bar, result, s.good ? GREEN : RED);
            if (cards.isEmpty()) {
                p.tile(0, 33, 288, 40, CARD);
                p.fit(8, 45, 272, panel(viewer, empty), BODY, MUTED, false);
            }
            // Four rows leave no space to move the page until the heads fit the text rows, so the cards start on one.
            boolean full = cards.size() > 6;
            for (int i = 0; i < cards.size(); i++) drawCard(p, cards.get(i), i, single ? 33 : full ? 36 : 32, single, s.screen);
            footer(p, full ? h-13 : h-18, s, pending);
            return p.canvas.build();
        });
    }

    /** Back or a second action on the left, the main action on the right. The page controls take the last 106 pixels. */
    private void footer(CherryPanel<Action> p, int y, State s, int pending) {
        boolean narrow = s.pages() > 1;
        int w = narrow ? 86 : 141, right = narrow ? 90 : 147;
        switch (s.screen) {
            case REQUESTS -> p.button(0, y, 135, label("back"), QUIET, "FRIENDS", new Action(Op.FRIENDS, null));
            case FRIENDS -> {
                p.button(0, y, w, label("add.title"), QUIET, "ADD", new Action(Op.ADD, null));
                if (pending > 0) p.button(right, y, w, msg(narrow ? "social.gui.waiting" : "social.gui.pending",
                    Arg.number("count", pending)), MAIN, "requests", new Action(Op.REQUESTS, null));
            }
            case BLOCKS -> {
                p.button(0, y, w, label(narrow ? "return" : "back"), QUIET, "FRIENDS", new Action(Op.FRIENDS, null));
                p.button(right, y, w, label("pick.title"), REMOVE, "PICK", new Action(Op.PICK, null));
            }
            case ADD, PICK -> {
                boolean add = s.screen == Screen.ADD;
                p.button(0, y, w, label("return"), QUIET, add ? "FRIENDS" : "BLOCKS", new Action(add ? Op.FRIENDS : Op.BLOCKS, null));
                p.button(right, y, w, label("name.type"), MAIN, "TYPE", new Action(Op.TYPE, null));
            }
        }
        if (narrow) pager(p, y, s.page, s.pages(), Op.PAGE);
    }

    private void drawCard(CherryPanel<Action> p, Card card, int i, int top, boolean single, Screen screen) {
        Entry e = card.entry;
        boolean blocks = screen == Screen.BLOCKS, request = screen == Screen.REQUESTS;
        int w = single ? 288 : 142, h = single ? blocks ? 40 : 47 : 24;
        var c = new CherryPanel<Action>(p.scope, w, h);
        c.tile(0, 0, w, h, request || !single && card.online ? 0x332f45 : CARD);
        int y = single ? h/2-4 : 4;
        int x = single ? blocks ? 32 : 38 : 27;
        c.portrait(single ? blocks ? 13 : 17 : 10, h/2-4, e.id);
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
        p.canvas.at(i%2*146, top+i/2*27, target(card.name, new Action(Op.OPEN, e), c.canvas.build())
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

    private Layout<Action> confirmBlock(Player viewer, State s) {
        Entry e = s.selected;
        var effects = new ArrayList<Text>();
        if (s.ask.friend) effects.add(label("block.effect.friend"));
        effects.add(label("block.effect.both"));
        effects.add(label("block.effect.rest"));
        var plain = Choice.<Action>builder(label("block.ask")).theme(Theme.DARK).columns(2).addBody(Text.plain(e.name));
        effects.forEach(plain::addBody);
        plain.option(new Action(Op.CANCEL, e), label("cancel"))
            .option(ChoiceOption.builder(new Action(Op.APPROVE, e), label("block.player")).tone(Tone.DANGER).build());
        return CherryPanel.page(panel(viewer, label("block.ask")), plain.build(), scope -> {
            var p = new CherryPanel<Action>(scope, 288, 108);
            p.header(label("block.ask"), Text.plain(""));
            p.tile(0, 29, 288, 47, PURPLE);
            p.framedHead(12, 42, e.id);
            int y = effects.size() == 3 ? 33 : 38;
            p.fit(44, y, 232, Text.plain(e.name), MEDIUM, WHITE, true);
            for (int i = 0; i < effects.size(); i++)
                p.fit(44, y + 13 + i * 9, 240, panel(viewer, effects.get(i)), SMALL, i == 0 && s.ask.friend ? RED : MUTED, false);
            p.button(0, 93, 141, label("cancel"), QUIET, "CANCEL-" + e.key(), new Action(Op.CANCEL, e));
            p.button(147, 93, 141, label("block.player"), CONFIRM, "confirm-" + e.key(), new Action(Op.APPROVE, e));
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
        plain.option(ChoiceOption.builder(new Action(Op.BLOCK, e), label("block.player")).tone(Tone.DANGER).build());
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
            if (tp && target != null) p.button(98, second, 94, label("teleport"), MAIN, "TP-" + e.key(), new Action(Op.TP, e));
            p.button(197, second, 91, label("block.player"), REMOVE, "BLOCK-" + e.key(), new Action(Op.BLOCK, e));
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
        return form(viewer, s, header);
    }

    private Draft nameDraft(Player viewer, boolean add) {
        var input = TextInput.builder("name", panel(viewer, label("name.label"))).maxLength(32).build();
        return new Draft(Form.builder(panel(viewer, label(add ? "add.title" : "pick.title"))).theme(Theme.DARK)
            .input(input).submit(panel(viewer, label(add ? "add.send" : "name.next"))).build(), input);
    }

    private Layout<Action> typeName(Player viewer, State s) {
        boolean add = s.screen == Screen.ADD;
        Text hint = label(add ? "add.hint" : "pick.hint");
        return form(viewer, s, new UiComponent<>() {
            @Override public Node<Action> build(BuildScope scope) {
                var p = new CherryPanel<Action>(scope, 288, 63);
                p.header(label(add ? "add.title" : "pick.title"), Text.plain(""));
                p.fit(6, 31, 276, panel(viewer, hint), BODY, MUTED, false);
                var result = lines(scope, viewer, s.status, 2);
                if (!result.isEmpty()) p.result(63 - resultHeight(result.size()), result, RED);
                return p.canvas.build();
            }

            @Override public Node<Action> buildPlain(BuildScope scope) {
                var text = Node.<Action>text(hint);
                return s.status == null ? text : Node.column(2, text, Node.text(dialog(viewer, s.status)));
            }
        });
    }

    /** A page with one text field: Send or Next, and Back below it. */
    private Layout<Action> form(Player viewer, State s, UiComponent<Action> header) {
        Text back = panel(viewer, label("return"));
        UiComponent<Action> backFace = scope -> new CherryPanel<Action>(scope, 278, 15).face(278, 15, back, QUIET, false);
        return FormPage.<Action>of(s.draft.form, answer -> new Action(Op.SEND, 0, s.selected, answer.get(s.draft.input)))
            .theme(Theme.DARK).noTitle().header(header, 63).below("CANCEL", target(back, new Action(Op.CANCEL, s.selected), backFace))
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
        if (a.op == Op.CANCEL || s.ask != null && (a.op != Op.APPROVE || !s.selected.equals(a.entry)))
            return s.screen.people() ? people(viewer, s.screen, s.page, null) : done(s.select(s.selected));
        Entry e = a.entry;
        return switch (a.op) {
            case CANCEL -> throw new AssertionError("Answered above");
            case ADD -> people(viewer, Screen.ADD, 1, null);
            case PICK -> people(viewer, Screen.PICK, 1, null);
            case TYPE -> s.screen.people() ? done(s.write(nameDraft(viewer, s.screen == Screen.ADD))) : done(s);
            case BLOCKS -> scheduler.async().supply(() -> UiPage.next(load(owner, Screen.BLOCKS, 1)));
            case BLOCK -> done(s.confirm(e, new Ask(Op.BLOCK, true)));
            case SHEET -> done(s.turn(a.page));
            case OPEN -> s.screen == Screen.ADD ? add(viewer, s, Bukkit.getPlayer(e.id), e.name, world, token)
                : s.screen == Screen.PICK ? askToBlock(viewer, s, e) : s.selected != null ? done(s) : scheduler.async().supply(() -> {
                State fresh = load(owner, s.screen, s.page);
                var current = fresh.find(e.key());
                if (current.isEmpty() && s.screen == Screen.REQUESTS) return UiPage.next(fresh.say(msg("social.request.expired"), false));
                return UiPage.next(fresh.select(current.orElse(null)));
            });
            case PAGE -> s.screen.people() ? people(viewer, s.screen, a.page, null) : scheduler.async().supply(() -> UiPage.next(load(owner, s.screen, a.page)));
            case BACK -> scheduler.async().supply(() -> UiPage.next(load(owner, s.screen, s.page)));
            case FRIENDS -> scheduler.async().supply(() -> UiPage.next(load(owner, Screen.FRIENDS, 1)));
            case REQUESTS -> scheduler.async().supply(() -> UiPage.next(load(owner, Screen.REQUESTS, 1)));
            case ACCEPT, DENY -> answer(viewer, s, a, world, token);
            case MSG -> write(viewer, s, e, world, token);
            case SEND -> s.screen.people() ? typed(viewer, s, a.text, world, token) : send(viewer, s, a, world);
            case TP -> scheduler.entity(viewer).supply(() -> valid(viewer, world, token))
                .thenCompose(ok -> ok ? scheduler.async().supply(() -> check(owner, e)) : CompletableFuture.completedFuture(null))
                .thenApplyAsync(result -> {
                    if (result == null || !valid(viewer, world, token)) return UiPage.end();
                    return teleport(viewer, s, e, result);
                }, scheduler.entity(viewer));
            case REMOVE -> done(s.confirm(e, new Ask(Op.REMOVE, true)));
            case APPROVE, STAR, UNBLOCK -> {
                if (a.op == Op.APPROVE && s.ask == null) yield done(s);
                if (a.op == Op.APPROVE && s.ask.op == Op.BLOCK) yield block(viewer, s, e, world, token);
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
            return UiPage.next(s.select(e).say(feedback, false));
        }
        if (feedback == null) friends.teleportToFriend(viewer, Presence.find(viewer, e.id), e.name, teleportService);
        else messages.send(viewer, feedback);
        return UiPage.end();
    }

    private CompletionStage<Optional<State>> write(Player viewer, State s, Entry e, UUID world, Visit token) {
        return scheduler.async().supply(() -> check(viewer.getUniqueId(), e)).thenComposeAsync(access -> {
            if (!valid(viewer, world, token)) return done(null);
            Text refusal = refusal(viewer, e, access);
            if (refusal == null) return done(s.write(draft(viewer, e)));
            messages.send(viewer, refusal);
            return profileAfter(viewer, s, e, new Reply(false, refusal));
        }, scheduler.entity(viewer));
    }

    /**
     * Runs {@code /friend msg} as if the player had typed it. Plugins that mute, filter or log commands see it, and the
     * command makes all the checks. Closing the window after Send does not take the message back.
     */
    private CompletionStage<Optional<State>> send(Player viewer, State s, Action a, UUID world) {
        Entry e = a.entry;
        String text = FriendService.messageBody(a.text);
        if (text.isEmpty()) return done(s.say(label("message.empty"), false));
        if (!eligible(viewer, world)) return unavailable(viewer);
        var answer = new AtomicReference<MessageReply>();
        sending.put(viewer.getUniqueId(), answer);
        try {
            viewer.chat("/friend msg " + e.name + " " + text);
        } finally {
            sending.remove(viewer.getUniqueId());
        }
        // Another plugin can cancel the command, answer it itself or change the receiver, and the command can fail.
        var reply = answer.get();
        return profileAfter(viewer, s, e, reply == null ? new Reply(false, label("message.unconfirmed"))
            : new Reply(reply.done(), reply.done() ? msg("social.gui.message.sent", Arg.string("player", reply.receiver())) : reply.text()));
    }

    /** The command reports here what became of the message, for the form that ran it. */
    public void messageAnswered(Player sender, MessageReply reply) {
        var answer = sending.get(sender.getUniqueId());
        if (answer != null) answer.set(reply);
    }

    private CompletionStage<Optional<State>> profileAfter(Player viewer, State s, Entry e, Reply reply) {
        return scheduler.async().supply(() -> {
            State fresh = load(viewer.getUniqueId(), Screen.FRIENDS, s.page);
            return UiPage.next(fresh.select(fresh.find(e.key()).orElse(null)).say(reply.text(), reply.done()));
        });
    }

    /** The online players the viewer can see, without friends (ADD) or without blocked players (PICK). Server thread. */
    private CompletionStage<Optional<State>> people(Player viewer, Screen screen, int page, Reply reply) {
        UUID owner = viewer.getUniqueId();
        var online = Bukkit.getOnlinePlayers().stream().filter(p -> !p.equals(viewer) && Presence.isOnlineFor(viewer, p))
            .map(p -> new Entry(p.getUniqueId(), "", p.getName(), null, false, false, null, 0))
            .sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).toList();
        return scheduler.async().supply(() -> {
            Set<String> left = screen == Screen.ADD
                ? friends.menuFriends(owner).stream().map(f -> f.getFriendUuid()).collect(Collectors.toSet())
                : friends.menuBlocks(owner).stream().map(b -> b.getBlockedUuid()).collect(Collectors.toSet());
            var rows = online.stream().filter(e -> !left.contains(e.id.toString())).toList();
            var fresh = new State(screen, rows, Math.min(page, Math.max(1, Math.ceilDiv(rows.size(), SIZE))));
            return UiPage.next(reply == null ? fresh : fresh.say(reply.text(), reply.done()));
        });
    }

    private CompletionStage<Optional<State>> add(Player viewer, State s, Player target, String name, UUID world, Visit token) {
        UUID owner = viewer.getUniqueId();
        CompletionStage<Reply> asked;
        if (!Presence.isOnlineFor(viewer, target)) {
            asked = CompletableFuture.completedFuture(new Reply(false, msg("social.player.not.online", Arg.string("player", name))));
        } else if (target.equals(viewer)) {
            asked = CompletableFuture.completedFuture(new Reply(false, msg("social.cannot.add.self")));
        } else {
            asked = scheduler.serial("social-menu").supply(() -> latest.get(owner) == token
                ? friends.requestFriend(viewer, target) : new Reply(false, label("changed")));
        }
        return asked.thenComposeAsync(reply -> {
            if (viewer.isOnline()) messages.send(viewer, reply.text());
            if (!valid(viewer, world, token)) return done(null);
            // A refused name stays in the field, ready to be corrected.
            return s.draft != null && !reply.done() ? done(s.say(reply.text(), false)) : people(viewer, Screen.ADD, s.page, reply);
        }, scheduler.entity(viewer));
    }

    private CompletionStage<Optional<State>> typed(Player viewer, State s, String text, UUID world, Visit token) {
        String name = text.strip();
        if (name.isEmpty()) return done(s.say(label("name.empty"), false));
        boolean add = s.screen == Screen.ADD;
        // A command argument cannot contain these, so no such player can exist for the command either.
        if (!FriendService.messageBody(name).equals(name) || name.chars().anyMatch(Character::isWhitespace))
            return done(s.say(msg(add ? "social.player.not.online" : "social.player.not.exist", Arg.string("player", name)), false));
        if (add) return add(viewer, s, Bukkit.getPlayerExact(name), name, world, token);
        OfflinePlayer known = friends.knownPlayer(name);
        // An uncached name can wait for a network request.
        @SuppressWarnings("deprecation")
        CompletionStage<OfflinePlayer> lookup = known != null ? CompletableFuture.completedFuture(known)
            : scheduler.async().supply(() -> Bukkit.getOfflinePlayer(name));
        return lookup.thenComposeAsync(found -> {
            if (!valid(viewer, world, token)) return done(null);
            Text refusal = friends.blockRefusal(viewer, name, found);
            return refusal != null ? done(s.say(refusal, false))
                : askToBlock(viewer, s, new Entry(found.getUniqueId(), "", name, null, false, false, null, 0));
        }, scheduler.entity(viewer));
    }

    private CompletionStage<Optional<State>> askToBlock(Player viewer, State s, Entry e) {
        return scheduler.async().supply(() -> UiPage.next(s.confirm(e,
            new Ask(Op.BLOCK, friends.menuFriends(viewer.getUniqueId()).stream()
                .anyMatch(f -> f.getFriendUuid().equals(e.id.toString()))))));
    }

    private CompletionStage<Optional<State>> block(Player viewer, State s, Entry e, UUID world, Visit token) {
        UUID owner = viewer.getUniqueId();
        String stored = friends.nameToBlock(viewer, e.id, e.name);
        return scheduler.serial("social-menu").supply(() -> latest.get(owner) == token
                ? friends.block(owner, e.id, stored, e.name) : new BlockReply(false, label("changed"), false))
            .thenComposeAsync(reply -> {
                if (viewer.isOnline()) friends.tellBlocked(viewer, reply);
                if (!valid(viewer, world, token)) return done(null);
                return scheduler.async().supply(() -> UiPage.next(load(owner, s.screen.people() ? Screen.BLOCKS : Screen.FRIENDS,
                    s.screen.people() ? 1 : s.page).say(reply.text(), reply.done())));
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
                    if (!reply.done() && open.isPresent()) return UiPage.next(rest.select(open.get()).say(reply.text(), false));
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
