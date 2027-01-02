package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.TypingPlayer;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.OfflinePlayerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Sending a request and blocking from the menus, and the private message form as other plugins see it. */
@UltiToolsTest(UltiSocial.class)
class AddAndBlockTest {
    @Autowired private UltiSocial module;
    @Autowired private SocialMenus menus;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    private ServerMock server;
    private TestDialogs dialogs;
    private DialogSteps steps;
    private PlayerMock viewer;
    private PlayerMock other;
    private Mute mute;

    @BeforeEach
    void prepare(ServerMock server, TestDialogs dialogs) {
        this.server = server;
        this.dialogs = dialogs;
        viewer = TypingPlayer.join(server, "Viewer");
        other = TypingPlayer.join(server, "Other");
        steps = new DialogSteps(dialogs, new TestTime(server), viewer);
        drain();
    }

    @AfterEach
    void restore() {
        friends.getConfig().setMaxFriends(50);
        // The tests of a class share one server.
        List.copyOf(server.getOnlinePlayers()).forEach(PlayerMock::disconnect);
        if (mute != null) org.bukkit.event.HandlerList.unregisterAll(mute);
    }

    private void drain() { chat(viewer); chat(other); }

    private static List<String> chat(PlayerMock player) {
        var lines = new ArrayList<String>();
        for (var line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage())
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        return lines;
    }

    private String text(String key, Arg... args) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(Text.of(messages.key(key), args), viewer));
    }

    private void befriend() {
        assertThat(friends.sendRequest(other, viewer)).isTrue();
        assertThat(friends.acceptRequest(viewer, "Other")).isTrue();
        drain();
    }

    private void blockRow(PlayerMock blocker, PlayerMock blocked) {
        module.getDataOperator(BlacklistData.class).insert(
            BlacklistData.create(blocker.getUniqueId(), blocked.getUniqueId(), blocked.getName()));
        friends.clearCache(blocker.getUniqueId());
    }

    private String page() { return String.join(" ", steps.layout().lines()); }

    private List<String> keys() { return steps.layout().targets().stream().filter(t -> t.clickable()).map(t -> t.key()).toList(); }

    private void openAdd() {
        menus.openFriends(viewer);
        steps.settle();
        steps.click("ADD");
    }

    private void openPick() {
        menus.openBlacklist(viewer);
        steps.settle();
        steps.click("PICK");
    }

    private void type(String name) {
        steps.click("TYPE");
        steps.time().advance(Duration.ofSeconds(1));
        submit(name);
    }

    private void submit(String name) {
        dialogs.submit(viewer, Map.of("name", name));
        steps.settle();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRequestIsSentByCardOrByName(boolean typed) {
        openAdd();
        if (typed) type("other"); else steps.click("open-");
        assertThat(page()).contains("Add a friend", "Friend request sent to Other!");
        assertThat(friends.getPendingRequests(other.getUniqueId())).hasSize(1);
        assertThat(chat(viewer)).containsExactly("Friend request sent to Other!");
        assertThat(chat(other)).hasSize(1).first().asString().startsWith("Viewer wants to be your friend");
        steps.click("open-");
        assertThat(page()).contains("You have already sent a friend request to Other!");
        assertThat(friends.getPendingRequests(other.getUniqueId())).hasSize(1);
        steps.click("FRIENDS");
        assertThat(keys()).contains("ADD");
    }

    @Test
    void theListLeavesOutFriendsYourselfAndHiddenPlayers() {
        befriend();
        var hidden = TypingPlayer.join(server, "Hidden");
        viewer.hidePlayer(MockBukkit.createMockPlugin(), hidden);
        openAdd();
        assertThat(keys()).containsExactlyInAnyOrder("FRIENDS", "TYPE");
        assertThat(page()).contains("Nobody else is online").doesNotContain("Hidden", "Other");
        TypingPlayer.join(server, "Third");
        openAdd();
        assertThat(keys()).filteredOn(key -> key.startsWith("open-")).hasSize(1);
        assertThat(page()).contains("Third", "1 online");
    }

    @ParameterizedTest
    @ValueSource(strings = {"friend", "blocked", "full", "self", "hidden", "nobody", "blank", "spaces", "colors"})
    void aRefusedNameStaysInTheFormWithTheReason(String why) {
        String name = switch (why) {
            case "friend", "blocked", "full", "hidden" -> "Other";
            case "self" -> "Viewer";
            case "nobody" -> "Nobody";
            case "blank" -> "  ";
            case "spaces" -> "Other x";
            case "colors" -> "\u00a7cOther";
            default -> throw new AssertionError(why);
        };
        switch (why) {
            case "friend" -> befriend();
            case "blocked" -> blockRow(other, viewer);
            case "full" -> friends.getConfig().setMaxFriends(0);
            case "hidden" -> viewer.hidePlayer(MockBukkit.createMockPlugin(), other);
            default -> { }
        }
        openAdd();
        type(name);
        var player = Arg.string("player", name);
        String reason = switch (why) {
            case "friend" -> text("social.already.friends", player);
            case "blocked" -> text("social.blocked", player);
            case "full" -> text("social.max.friends.reached");
            case "self" -> text("social.cannot.add.self");
            case "blank" -> text("social.gui.name.empty");
            case "colors" -> "is not online";
            default -> text("social.player.not.online", player);
        };
        assertThat(page()).contains("Add a friend", reason);
        assertThat(friends.getPendingRequests(other.getUniqueId())).isEmpty();
        assertThat(chat(other)).isEmpty();
        // The same form is still open: a corrected name works, or the same reason comes again.
        steps.time().advance(Duration.ofSeconds(1));
        dialogs.clickKey(viewer, "CANCEL", Map.of("name", "x"));
        steps.settle();
        assertThat(keys()).contains("TYPE", "FRIENDS");
    }

    @Test
    void aCardChecksThePlayerAgain() {
        openAdd();
        other.disconnect();
        steps.click("open-");
        assertThat(page()).contains("Other is not online!", "Nobody else is online");
        other = TypingPlayer.join(server, "Later");
        openAdd();
        viewer.setOp(false);
        dialogs.clickKey(viewer, steps.key("open-"));
        steps.settle();
        assertThat(friends.getPendingRequests(other.getUniqueId())).isEmpty();
    }

    @Test
    void askingBackSomeoneWhoAskedAcceptsTheirRequest() {
        assertThat(friends.sendRequest(other, viewer)).isTrue();
        openAdd();
        steps.click("open-");
        assertThat(page()).contains("You and Other are now friends!", "Nobody else is online");
        assertThat(friends.menuFriends(viewer.getUniqueId())).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"profile", "card", "name"})
    void blockingAsksFirstAndSaysWhatHappens(String from) {
        befriend();
        for (boolean confirmed : new boolean[]{false, true}) {
            if (from.equals("profile")) {
                menus.openFriends(viewer);
                steps.settle();
                steps.click("open-");
                steps.click("BLOCK");
            } else {
                openPick();
                if (from.equals("card")) steps.click("open-"); else type("Other");
            }
            assertThat(page()).contains("Block player?", "Other", "You stop being friends. Unblocking does not undo this.",
                "No requests, private messages or teleports between you.", "Public chat and other plugins are not affected.");
            assertThat(keys()).satisfiesExactly(left -> assertThat(left).startsWith("CANCEL"), right -> assertThat(right).startsWith("confirm"));
            assertThat(friends.menuBlocks(viewer.getUniqueId())).isEmpty();
            steps.click(confirmed ? "confirm-" : "CANCEL");
            assertThat(friends.menuFriends(viewer.getUniqueId())).hasSize(confirmed ? 0 : 1);
            if (!confirmed) assertThat(steps.key(from.equals("profile") ? "STAR" : "TYPE")).isNotNull();
        }
        assertThat(friends.menuBlocks(viewer.getUniqueId())).hasSize(1);
        assertThat(page()).contains("You have blocked Other");
        assertThat(keys()).contains(from.equals("profile") ? "ADD" : "PICK");
        assertThat(chat(viewer)).containsExactly("You have blocked Other", "(Friend relationship has been automatically removed)");
        assertThat(chat(other)).isEmpty();
    }

    @Test
    void someoneWhoIsNoFriendGetsNoLineAboutTheFriendship() {
        openPick();
        steps.click("open-");
        assertThat(page()).doesNotContain("You stop being friends");
        steps.click("confirm-");
        assertThat(chat(viewer)).containsExactly("You have blocked Other");
        steps.click("PICK");
        assertThat(keys()).as("already blocked").containsExactlyInAnyOrder("BLOCKS", "TYPE");
        steps.click("BLOCKS");
        assertThat(page()).contains("Other");
    }

    @Test
    void anOfflinePlayerCanBeBlockedByName() {
        server.getPlayerList().addOfflinePlayer(new OfflinePlayerMock("Gone") {
            @Override public boolean hasPlayedBefore() { return true; }
        });
        openPick();
        type("Gone");
        steps.click("confirm-");
        assertThat(friends.menuBlocks(viewer.getUniqueId())).singleElement()
            .satisfies(row -> assertThat(row.getBlockedName()).isEqualTo("Gone"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Viewer|You cannot block yourself!", "Nobody|Player Nobody does not exist!",
        "a b|Player a b does not exist!", "''|Type a name first"})
    void aNameThatCannotBeBlockedStaysInTheForm(String name, String reason) {
        openPick();
        type(name);
        assertThat(page()).contains("Block a player", reason);
        assertThat(friends.menuBlocks(viewer.getUniqueId())).isEmpty();
    }

    @Test
    void aHiddenPlayerOnTheirFirstVisitLooksLikeANameThatNeverJoined() {
        openPick();
        type("Nobody");
        String nobody = page();
        ((TypingPlayer) other).firstVisit = true;
        viewer.hidePlayer(MockBukkit.createMockPlugin(), other);
        openPick();
        type("Other");
        assertThat(page()).isEqualTo(nobody.replace("Nobody", "Other")).contains("Player Other does not exist!");
    }

    /** The menus act on a background thread. A list they left in the cache could keep a name that a rename just replaced. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void actionsFromTheMenusLeaveNoListInTheCache(boolean block) {
        var id = viewer.getUniqueId();
        if (block) {
            blockRow(viewer, other);
            assertThat(friends.block(id, other.getUniqueId(), "Other", "Other").done()).isFalse();
            module.getDataOperator(BlacklistData.class).update("blocked_name", "Renamed", friends.menuBlocks(id).getFirst().getId());
            assertThat(friends.getBlacklist(id)).singleElement().satisfies(row -> assertThat(row.getBlockedName()).isEqualTo("Renamed"));
        } else {
            befriend();
            // Joining fills the cache on the server thread.
            var third = TypingPlayer.join(server, "Third");
            friends.clearCache(id);
            assertThat(friends.requestFriend(viewer, third).done()).isTrue();
            module.getDataOperator(com.ultikits.plugins.social.entity.FriendshipData.class)
                .update("friend_name", "Renamed", friends.menuFriends(id).getFirst().getId());
            assertThat(friends.getFriends(id)).singleElement().satisfies(row -> assertThat(row.getFriendName()).isEqualTo("Renamed"));
        }
    }

    @Test
    void confirmingTwiceOrTooLateKeepsOneBlock() {
        openPick();
        steps.click("open-");
        blockRow(viewer, other);
        steps.click("confirm-");
        assertThat(page()).contains("Other is already on your blocklist!");
        assertThat(friends.menuBlocks(viewer.getUniqueId())).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"en,true", "zh,true", "en,false", "zh,false"})
    void everyNewPageFitsInBothViews(String language, boolean plain) {
        viewer.setLocale(Locale.forLanguageTag(language));
        for (int i = 0; i < 9; i++) TypingPlayer.join(server, "WWWWWWWWWWWWWWW" + i);
        friends.sendRequest(other, viewer);
        try (var probe = new PanelProbe(menus, viewer, messages, plain)) {
            menus.openFriends(viewer);
            steps.settle();
            if (plain) {
                dialogs.clickName(viewer, text("social.gui.add.title"));
                steps.settle();
                var shown = dialogs.current(viewer).orElseThrow();
                assertThat(shown.buttons()).contains(text("social.gui.name.type"), text("social.gui.return")).endsWith(text("social.gui.leave"));
                var page = probe.drawn().plain();
                assertThat(shown.body().size() * 27 + Math.ceilDiv(page.options().size(), page.columns()) * 22).isLessThanOrEqualTo(174);
                return;
            }
            steps.click("ADD");
            String scene = "rect 113,14 66x11 70446a";
            assertThat(probe.drawn().parts()).contains(scene, "key 0,139 FRIENDS", "key 90,139 TYPE");
            steps.click("pager.NEXT");
            assertThat(keys()).filteredOn(key -> key.startsWith("open-")).hasSize(2);
            steps.click("TYPE");
            assertThat(probe.drawn().parts()).contains(scene);
            steps.time().advance(Duration.ofSeconds(1));
            submit("Nobody");
            assertThat(probe.drawn().height()).isEqualTo(63);
            assertThat(probe.drawn().parts()).contains("rect 0,49 288x14 4a2a35");
            openPick();
            assertThat(probe.drawn().parts()).contains(scene);
            steps.click("open-");
            assertThat(probe.drawn().height()).isEqualTo(108);
            assertThat(probe.drawn().parts()).contains(scene, "rect 0,29 288x47 352e44", "head 16,46", "key 0,88 CANCEL", "key 147,88 confirm");
            assertThat(page()).doesNotContain("\u2026");
        }
    }

    // The private message form

    private final class Mute implements Listener {
        private final List<String> seen = new ArrayList<>();
        private String replacement;

        @EventHandler
        public void onCommand(PlayerCommandPreprocessEvent event) {
            // The mock server announces a dispatched command once more, without the slash.
            if (!event.getMessage().startsWith("/")) return;
            seen.add(event.getPlayer().getName() + " " + event.getMessage());
            if (replacement == null) event.setCancelled(true); else event.setMessage(replacement);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "-|No confirmation that the message was sent. Check the chat.",
        "/friend help|No confirmation that the message was sent. Check the chat.",
        "/friend msg Other ***|Message sent to Other",
        "/friend msg third ***|Message sent to Third"})
    void aPluginThatHandlesTheCommandAlsoHandlesTheForm(String replacement, String shown) {
        var third = TypingPlayer.join(server, "Third");
        assertThat(friends.sendRequest(third, viewer)).isTrue();
        assertThat(friends.acceptRequest(viewer, "Third")).isTrue();
        befriend();
        chat(third);
        mute = new Mute();
        mute.replacement = replacement;
        server.getPluginManager().registerEvents(mute, MockBukkit.createMockPlugin());
        menus.openFriends(viewer);
        steps.settle();
        steps.click("open-" + other.getUniqueId());
        steps.click("MSG");
        steps.time().advance(Duration.ofSeconds(1));
        dialogs.submit(viewer, Map.of("message", "bad word"));
        steps.settle();
        assertThat(mute.seen).containsExactly("Viewer /friend msg Other bad word");
        var delivered = List.of("[PM] Viewer \u2192 you: ***");
        assertThat(chat(other)).isEqualTo(shown.endsWith("Other") ? delivered : List.of());
        assertThat(chat(third)).isEqualTo(shown.endsWith("Third") ? delivered : List.of());
        assertThat(page()).contains(shown);
    }
}
