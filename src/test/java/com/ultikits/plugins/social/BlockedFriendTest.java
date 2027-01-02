package com.ultikits.plugins.social;
import com.ultikits.plugins.social.gui.DialogSteps;
import com.ultikits.ultitools.testkit.ui.TestDialogs;

import com.mojang.brigadier.suggestion.Suggestion;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.abstracts.data.BaseDataEntity;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.exceptions.ErrorCode;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;

import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.CommandSourceStackMock;
import org.mockbukkit.mockbukkit.command.brigadier.PaperCommandsMock;
import org.mockbukkit.mockbukkit.entity.OfflinePlayerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.AdditionalAnswers;
import org.mockito.Mockito;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Viewer has two friends. Between Viewer and Friend a block is stored beside the friendship, in one direction
 * or the other; Witness is an ordinary friend of both and the control.
 */
@UltiToolsTest(UltiSocial.class)
class BlockedFriendTest {
    @Autowired private UltiSocial module;
    @Autowired private FriendService friends;
    @Autowired private SocialMenus menus;
    @Autowired private SocialConfig config;
    @Autowired private Messages messages;
    private ServerMock server;
    private TestTime time;
    private TestDialogs dialogs;
    private Plugin hider;
    private DataOperator<FriendshipData> friendRows;
    private DataOperator<BlacklistData> blockRows;
    private PlayerMock viewer;
    private PlayerMock witness;
    private PlayerMock friend;

    enum Blocker { VIEWER, FRIEND }

    enum Presence { ONLINE, HIDDEN, OFFLINE }

    @BeforeEach
    void threeFriends(ServerMock server, TestDialogs dialogs) throws Exception {
        this.server = server;
        this.dialogs = dialogs;
        time = new TestTime(server);
        hider = MockBukkit.createMockPlugin("Hider");
        config.setNotifyFriendOnline(true);
        config.setNotifyFriendOffline(true);
        config.setTpToFriendEnabled(true);
        config.setBlockedMessage(new SocialConfig("unused.yml").getBlockedMessage());
        // The module's tables and teleport cooldowns outlive one test.
        ((Map<?, ?>) field("tpCooldowns").get(friends)).clear();
        friendRows = module.getDataOperator(FriendshipData.class);
        friendRows.getAll().forEach(row -> friendRows.delById(row.getId()));
        blockRows = module.getDataOperator(BlacklistData.class);
        blockRows.getAll().forEach(row -> blockRows.delById(row.getId()));
        viewer = join("Viewer");
        witness = join("Witness");
        friend = join("Friend");
        link(viewer, friend);
        link(witness, friend);
        link(viewer, witness);
        awaitNameUpdates();
        friend.teleport(friend.getLocation().add(9, 0, 0));
        friend.setGameMode(GameMode.ADVENTURE);
        witness.teleport(witness.getLocation().add(0, 0, 9));
        drainAll();
    }

    @AfterEach
    void disconnect() throws Exception {
        field("dataOperator").set(friends, friendRows);
        field("blacklistDataOperator").set(friends, blockRows);
        for (var online : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    // Commands

    @ParameterizedTest
    @CsvSource({
        "VIEWER, ONLINE, tp Friend", "VIEWER, HIDDEN, tp Friend", "VIEWER, OFFLINE, tp Friend",
        "FRIEND, ONLINE, tp Friend", "FRIEND, HIDDEN, tp Friend", "FRIEND, OFFLINE, tp Friend",
        "VIEWER, ONLINE, msg Friend hi", "VIEWER, HIDDEN, msg Friend hi", "VIEWER, OFFLINE, msg Friend hi",
        "FRIEND, ONLINE, msg Friend hi", "FRIEND, HIDDEN, msg Friend hi", "FRIEND, OFFLINE, msg Friend hi"})
    void commandsGiveTheBlacklistReplyWhateverThePresence(Blocker blocker, Presence presence, String input) {
        block(blocker);
        become(presence);
        var start = viewer.getLocation();

        assertThat(run(viewer, input)).containsExactly(blockedReply());
        assertThat(viewer.getLocation()).isEqualTo(start);
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();

        friends.setTpCooldown(viewer.getUniqueId());
        assertThat(run(viewer, input)).containsExactly(blockedReply());
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void commandsReadTheStoredBlockRatherThanCachedLists(Blocker blocker) {
        assertThat(friends.isBlocked(viewer.getUniqueId(), friend.getUniqueId())).isFalse();
        storeBlock(blocker);
        var start = viewer.getLocation();
        assertThat(run(viewer, "tp Friend")).containsExactly(blockedReply());
        assertThat(viewer.getLocation()).isEqualTo(start);
        friends.getBlacklist(viewer.getUniqueId());
        assertThat(run(viewer, "msg Friend hi")).containsExactly(blockedReply());
        assertThat(friend.nextComponentMessage()).isNull();
        // The refusal also refreshed the cached lists.
        assertThat(friends.isBlocked(viewer.getUniqueId(), friend.getUniqueId())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void otherFriendsAreStillReached(Blocker blocker) {
        block(blocker);
        run(viewer, "msg Witness hi");
        var prefix = Arg.text("prefix", Text.of(messages.key("social.msg.prefix")));
        assertThat(lines(witness)).containsExactly(
            line(witness, "social.msg.received", prefix, string("sender", "Viewer"), string("message", "hi")));
        assertThat(run(viewer, "tp Witness"))
            .containsExactly(line(viewer, "social.tp.success", string("player", "Witness")));
        assertThat(viewer.getLocation()).isEqualTo(witness.getLocation());
        assertThat(friends.canTeleport(viewer.getUniqueId())).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void aCustomBlacklistReplyIsUsedEverywhere(Blocker blocker) {
        config.setBlockedMessage("&bNot with {PLAYER}");
        block(blocker);
        var custom = Component.text("Not with Friend", NamedTextColor.AQUA);
        assertThat(run(viewer, "tp Friend")).containsExactly(custom);
        assertThat(run(viewer, "msg Friend hi")).containsExactly(custom);
        assertThat(clickFriend(MenuButton.TP)).containsExactly(custom);
        blockRows.getAll().forEach(row -> blockRows.delById(row.getId()));
        friends.clearCache(viewer.getUniqueId());
        friends.clearCache(friend.getUniqueId());
        openMessage();
        block(blocker);
        dialogs.submit(viewer, java.util.Map.of("message", "hi"));
        new DialogSteps(dialogs, time, viewer).settle();
        assertThat(lines(viewer)).containsExactly(custom);
        assertThat(friend.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void unblockingRestoresTheStoredFriendship(Blocker blocker) {
        block(blocker);
        assertThat(run(viewer, "tp Friend")).containsExactly(blockedReply());
        assertThat(suggest("tp")).containsExactly("Witness");

        if (blocker == Blocker.VIEWER) {
            run(viewer, "unblock Friend");
        } else {
            run(friend, "unblock Viewer");
        }
        drainAll();

        assertThat(suggest("tp")).containsExactly("Friend", "Witness");
        assertThat(run(viewer, "list")).contains(entry("online", "Friend"));
        run(viewer, "msg Friend hi");
        assertThat(lines(friend)).hasSize(1);
        assertThat(run(viewer, "tp Friend"))
            .containsExactly(line(viewer, "social.tp.success", string("player", "Friend")));
        assertThat(viewer.getLocation()).isEqualTo(friend.getLocation());
    }

    @ParameterizedTest
    @ValueSource(strings = {"tp Friend", "msg Friend hi", "TP", "MSG"})
    void aFailedReadEndsTheAction(String action) throws Exception {
        var start = viewer.getLocation();
        boolean click = !action.contains(" ");
        if (click) {
            menus.openFriends(viewer);
            var steps = new DialogSteps(dialogs, time, viewer);
            steps.settle();
            steps.click("open-" + friend.getUniqueId());
            time.advanceTicks(1);
        }
        var failing = observe("blacklistDataOperator", blockRows);
        Mockito.doThrow(new DataAccessException(ErrorCode.DATA_OPERATION_FAILED, "test")).when(failing).query();
        List<Component> replies;
        if (click) {
            new DialogSteps(dialogs, time, viewer).click(action);
            time.advanceTicks(3);
            replies = lines(viewer);
        } else {
            replies = run(viewer, action);
        }
        Mockito.verify(failing, Mockito.atLeastOnce()).query();
        assertThat(replies).doesNotContain(
            line(viewer, "social.tp.success", string("player", "Friend")),
            blockedReply());
        assertThat(dialogs.current(viewer)).isEmpty();
        assertThat(viewer.getLocation()).isEqualTo(start);
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
    }

    // List, menu and completion

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void listKeepsTheFriendAndShowsThemOffline(Blocker blocker) {
        block(blocker);
        assertThat(run(viewer, "list")).containsExactly(line(viewer, "social.list.header", Arg.number("count", 2)),
            entry("offline", "Friend"), entry("online", "Witness"));
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void menuShowsTheFriendExactlyAsWhenOffline(Blocker blocker) {
        block(blocker);
        var steps = new DialogSteps(dialogs, time, viewer);
        menus.openFriends(viewer);
        steps.settle();
        var cards = steps.layout().targets().toString();
        assertThat(cards).contains("Friend · ○ Offline", "Witness · ● Online");
        steps.click("open-" + friend.getUniqueId());
        assertThat(steps.layout().lines().toString()).doesNotContain(friend.getWorld().getName(), "Survival");
        friend.disconnect();
        menus.openFriends(viewer);
        steps.settle();
        assertThat(steps.layout().targets().toString()).isEqualTo(cards);
    }

    @ParameterizedTest
    @CsvSource({"VIEWER, ONLINE", "VIEWER, HIDDEN", "VIEWER, OFFLINE", "FRIEND, ONLINE", "FRIEND, HIDDEN", "FRIEND, OFFLINE"})
    void menuClicksGiveTheBlacklistReplyWhateverThePresence(Blocker blocker, Presence presence) {
        block(blocker);
        become(presence);
        var start = viewer.getLocation();
        menus.openFriends(viewer);
        time.advanceTicks(1);
        click(MenuButton.TP);
        time.advanceTicks(3);
        assertThat(lines(viewer)).containsExactly(blockedReply());
        assertThat(dialogs.current(viewer)).isEmpty();
        assertThat(viewer.getLocation()).isEqualTo(start);
        assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void completionLeavesTheFriendOutExceptForRemove(Blocker blocker) {
        block(blocker);
        for (var presence : List.of(Presence.ONLINE, Presence.OFFLINE)) {
            become(presence);
            assertThat(suggest("tp")).containsExactly("Witness");
            assertThat(suggest("msg")).containsExactly("Witness");
            assertThat(suggest("remove")).containsExactly("Friend", "Witness");
        }
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void completionFollowsABlockMadeWhileOnline(Blocker blocker) {
        assertThat(suggest("tp")).containsExactly("Friend", "Witness");
        var by = blocker == Blocker.VIEWER ? viewer : friend;
        var other = blocker == Blocker.VIEWER ? friend : viewer;
        assertThat(friends.addToBlacklist(by, other, null)).isTrue();
        friendRows.insert(FriendshipData.create(viewer.getUniqueId(), friend.getUniqueId(), "Friend", 1L));
        assertThat(suggest("tp")).containsExactly("Witness");
        assertThat(friends.removeFromBlacklist(by.getUniqueId(), other.getUniqueId())).isTrue();
        assertThat(suggest("tp")).containsExactly("Friend", "Witness");
    }

    // Notifications

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void joinAndQuitNoticesGoOnlyToOtherFriends(Blocker blocker) {
        block(blocker);
        server.getPluginManager().callEvent(new PlayerJoinEvent(friend, Component.empty()));
        assertThat(lines(witness)).containsExactly(line(witness, "social.friend.online", string("player", "Friend")));
        assertThat(lines(viewer)).isEmpty();
        friend.disconnect();
        assertThat(lines(witness)).containsExactly(line(witness, "social.friend.offline", string("player", "Friend")));
        assertThat(lines(viewer)).isEmpty();
    }

    // Ending the friendship

    @ParameterizedTest
    @CsvSource({"ONLINE, true, true", "HIDDEN, true, true", "OFFLINE, true, true",
        "ONLINE, true, false", "ONLINE, false, true", "ONLINE, false, false", "OFFLINE, false, false"})
    void blockingAgainEndsAStoredFriendship(Presence presence, boolean ownRow, boolean friendsRow) {
        block(Blocker.VIEWER);
        if (!ownRow) {
            deleteFriendRow(viewer, friend);
        }
        if (!friendsRow) {
            deleteFriendRow(friend, viewer);
        }
        become(presence);

        var expected = new ArrayList<>(List.of(line(viewer, "social.already.blocked", string("player", "Friend"))));
        if (ownRow || friendsRow) {
            expected.add(line(viewer, "social.auto.unfriend"));
        }
        assertThat(run(viewer, "block Friend")).isEqualTo(expected);
        assertThat(friendRowsBetween()).isZero();
        assertThat(blockRows.getAll()).hasSize(1);
        assertThat(friends.areFriends(viewer.getUniqueId(), friend.getUniqueId())).isFalse();
        assertThat(friends.areFriends(viewer.getUniqueId(), witness.getUniqueId())).isTrue();

        // Nothing is left to end, so the next one gives the one reply it always gave.
        assertThat(run(viewer, "block Friend"))
            .containsExactly(line(viewer, "social.already.blocked", string("player", "Friend")));
        assertThat(blockRows.getAll()).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"VIEWER, false", "VIEWER, true", "FRIEND, false", "FRIEND, true"})
    void removeStillEndsTheFriendshipAndKeepsTheBlock(Blocker blocker, boolean menu) {
        block(blocker);
        assertThat(friendRowsBetween()).isEqualTo(2);
        var replies = menu ? clickFriend(MenuButton.REMOVE) : run(viewer, "remove Friend");
        assertThat(replies).containsExactly(line(viewer, "social.friend.removed", string("player", "Friend")));
        assertThat(friendRowsBetween()).isZero();
        assertThat(blockRows.getAll()).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(Blocker.class)
    void nothingIsRemovedByItself(Blocker blocker) {
        block(blocker);
        run(viewer, "list");
        run(viewer, "tp Friend");
        run(viewer, "msg Friend hi");
        clickFriend(MenuButton.TP);
        clickFriend(MenuButton.STAR);
        assertThat(friendRowsBetween()).isEqualTo(2);
        assertThat(blockRows.getAll()).hasSize(1);
    }

    // Number of reads

    @Test
    void readsDoNotGrowWithOfflineFriends() throws Exception {
        var few = reads();
        for (int i = 0; i < 30; i++) {
            var offline = UUID.randomUUID();
            friendRows.insert(FriendshipData.create(viewer.getUniqueId(), offline, "Offline" + i, 1L));
            friendRows.insert(FriendshipData.create(offline, viewer.getUniqueId(), "Viewer", 1L));
        }
        var many = reads();
        assertThat(many).isEqualTo(few);
    }

    /** Reads of both tables per operation, each starting with empty caches. */
    private Map<String, Long> reads() throws Exception {
        var counts = new LinkedHashMap<String, Long>();
        counts.put("list", readsOf(() -> run(viewer, "list")));
        counts.put("menu", readsOf(() -> { menus.openFriends(viewer); new DialogSteps(dialogs, time, viewer).settle(); }));
        counts.put("completion", readsOf(() -> suggest("tp")));
        counts.put("join", readsOf(() -> server.getPluginManager().callEvent(new PlayerJoinEvent(viewer, Component.empty()))));
        counts.put("quit", readsOf(() -> server.getPluginManager().callEvent(
            new PlayerQuitEvent(viewer, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED))));
        drainAll();
        return counts;
    }

    private long readsOf(Runnable action) throws Exception {
        for (var player : List.of(viewer, witness, friend)) {
            friends.clearCache(player.getUniqueId());
        }
        var reads = new AtomicLong();
        countReads(observe("dataOperator", friendRows), friendRows, reads);
        countReads(observe("blacklistDataOperator", blockRows), blockRows, reads);
        action.run();
        field("dataOperator").set(friends, friendRows);
        field("blacklistDataOperator").set(friends, blockRows);
        return reads.get();
    }

    /** A join also updates stored names in the background; those reads are not counted. */
    private static <T extends BaseDataEntity<String>> void countReads(DataOperator<T> table, DataOperator<T> rows,
                                                                      AtomicLong reads) {
        Mockito.doAnswer(call -> {
            if (Bukkit.isPrimaryThread()) {
                reads.incrementAndGet();
            }
            return rows.query();
        }).when(table).query();
    }

    // Helpers

    private void block(Blocker blocker) {
        storeBlock(blocker);
        friends.clearCache(viewer.getUniqueId());
        friends.clearCache(friend.getUniqueId());
    }

    private void storeBlock(Blocker blocker) {
        var by = blocker == Blocker.VIEWER ? viewer : friend;
        var other = blocker == Blocker.VIEWER ? friend : viewer;
        blockRows.insert(BlacklistData.create(by.getUniqueId(), other.getUniqueId(), other.getName(), null, 1L));
    }

    private void become(Presence presence) {
        if (presence == Presence.HIDDEN) {
            viewer.hidePlayer(hider, friend);
        } else if (presence == Presence.OFFLINE) {
            friend.disconnect();
        }
        drainAll();
    }

    private void deleteFriendRow(PlayerMock owner, PlayerMock other) {
        friendRows.query().where("player_uuid").eq(owner.getUniqueId().toString())
            .where("friend_uuid").eq(other.getUniqueId().toString()).delete();
        friends.clearCache(owner.getUniqueId());
    }

    private long friendRowsBetween() {
        var pair = List.of(viewer.getUniqueId().toString(), friend.getUniqueId().toString());
        return friendRows.getAll().stream()
            .filter(row -> pair.contains(row.getPlayerUuid()) && pair.contains(row.getFriendUuid())).count();
    }

    private static java.lang.reflect.Field field(String name) throws NoSuchFieldException {
        var field = FriendService.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private <T> T observe(String fieldName, T real) throws Exception {
        T observed = (T) Mockito.mock(DataOperator.class, AdditionalAnswers.delegatesTo(real));
        field(fieldName).set(friends, observed);
        return observed;
    }

    private PlayerMock join(String name) {
        var offline = new OfflinePlayerMock(name);
        // The background name update of a join writes the blacklist last: see awaitNameUpdates.
        blockRows.insert(BlacklistData.create(new UUID(0, 1), offline.getUniqueId(), "Before", null, 1L));
        var player = offline.join(server);
        player.setOp(true);
        player.setLocale(Locale.US);
        return player;
    }

    /** Lets the joins above finish updating stored names, then removes the rows that showed it. */
    private void awaitNameUpdates() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (blockRows.getAll().stream().anyMatch(row -> row.getBlockedName().equals("Before"))) {
            assertThat(System.nanoTime()).as("background name update did not run").isLessThan(deadline);
            LockSupport.parkNanos(1_000_000);
            time.advanceTicks(1);
        }
        blockRows.getAll().forEach(row -> blockRows.delById(row.getId()));
    }

    private void link(PlayerMock first, PlayerMock second) {
        assertThat(friends.sendRequest(first, second)).isTrue();
        assertThat(friends.acceptRequest(second, first.getName())).isTrue();
    }

    private List<Component> run(PlayerMock who, String input) {
        assertThat(server.dispatchCommand(who, "friend " + input)).isTrue();
        time.advanceTicks(2);
        return lines(who);
    }

    private static List<Component> lines(PlayerMock who) {
        var lines = new ArrayList<Component>();
        for (var line = who.nextComponentMessage(); line != null; line = who.nextComponentMessage()) {
            lines.add(line);
        }
        return lines;
    }

    private List<String> suggest(String subcommand) {
        var dispatcher = PaperCommandsMock.INSTANCE.getDispatcherInternal();
        var source = new CommandSourceStackMock(viewer.getLocation(), viewer, viewer);
        return dispatcher.getCompletionSuggestions(dispatcher.parse("friend " + subcommand + " ", source)).join()
            .getList().stream().map(Suggestion::getText).toList();
    }

    private Component line(PlayerMock who, String key, Arg... args) {
        return messages.render(Text.of(messages.key(key), args), who);
    }

    private Component blockedReply() {
        return line(viewer, "social.blocked", string("player", "Friend"));
    }

    private Component entry(String status, String name) {
        return line(viewer, "social.list.entry", Arg.text("favorite", Text.plain("")),
            Arg.text("status", Text.of(messages.key("social.status." + status))), string("player", name));
    }

    /** Opens the friend menu as Viewer, clicks Friend and returns the replies. */
    private List<Component> clickFriend(MenuButton kind) {
        menus.openFriends(viewer);
        time.advanceTicks(1);
        click(kind);
        time.advanceTicks(3);
        return lines(viewer);
    }

    private enum MenuButton { TP, MSG, STAR, REMOVE }

    private void click(MenuButton kind) {
        var steps = new DialogSteps(dialogs, time, viewer);
        steps.settle();
        steps.click("open-" + friend.getUniqueId());
        if (kind == MenuButton.TP) {
            assertThat(steps.layout().targets()).noneMatch(t -> t.key().startsWith("TP") || t.key().startsWith("MSG"));
            steps.plainTeleport(menus, messages);
            return;
        }
        steps.click(kind.name());
        if (kind == MenuButton.REMOVE) steps.answer(true);
    }

    private void openMessage() {
        menus.openFriends(viewer);
        var steps = new DialogSteps(dialogs, time, viewer);
        steps.settle();
        steps.click("open-" + friend.getUniqueId());
        steps.click("MSG");
        time.advance(java.time.Duration.ofSeconds(1));
    }

    private void drainAll() {
        for (var player : List.of(viewer, witness, friend)) {
            lines(player);
        }
    }
}
