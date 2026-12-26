package com.ultikits.plugins.social;

import com.mojang.brigadier.suggestion.Suggestion;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.item.ItemRenderer;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.GridSlot;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.CommandSourceStackMock;
import org.mockbukkit.mockbukkit.command.brigadier.PaperCommandsMock;
import org.mockbukkit.mockbukkit.entity.OfflinePlayerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.Mockito;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Three mutual friends: another plugin hides Friend from Viewer, while Witness still sees Friend. For
 * Viewer everything matches a friend who is offline; for Witness nothing changes.
 */
@UltiToolsTest(UltiSocial.class)
class HiddenFriendTest {
    @Autowired private UltiSocial module;
    @Autowired private FriendService friends;
    @Autowired private SocialMenus menus;
    @Autowired private SocialConfig config;
    @Autowired private Messages messages;
    @Autowired private ItemRenderer itemRenderer;
    private ServerMock server;
    private TestTime time;
    private Plugin hider;
    private PlayerMock viewer;
    private PlayerMock witness;
    private PlayerMock friend;

    /** Why Viewer does not see Friend. Both must look the same. */
    enum Absence { HIDDEN, OFFLINE }

    @BeforeEach
    void threeFriends(ServerMock server) throws ReflectiveOperationException {
        this.server = server;
        time = new TestTime(server);
        hider = MockBukkit.createMockPlugin("Hider");
        config.setNotifyFriendOnline(true);
        config.setNotifyFriendOffline(true);
        // The module's tables and teleport cooldowns outlive one test.
        var cooldowns = FriendService.class.getDeclaredField("tpCooldowns");
        cooldowns.setAccessible(true);
        ((Map<?, ?>) cooldowns.get(friends)).clear();
        var friendRows = module.getDataOperator(FriendshipData.class);
        friendRows.getAll().forEach(row -> friendRows.delById(row.getId()));
        var blockRows = module.getDataOperator(BlacklistData.class);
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
        drainAll();
    }

    @AfterEach
    void disconnect() {
        HandlerList.unregisterAll(hider);
        for (var online : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    // Commands

    @ParameterizedTest
    @EnumSource(Absence.class)
    void listShowsTheFriendOfflineOnlyToTheViewer(Absence absence) {
        makeAbsent(absence);
        assertThat(run(viewer, "list")).contains(entry(viewer, "offline", "Friend"), entry(viewer, "online", "Witness"));
        if (absence == Absence.HIDDEN) {
            assertThat(run(witness, "list")).contains(entry(witness, "online", "Friend"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"tp Friend", "tp friend", "msg Friend hello", "msg Friend", "add Friend", "add friend"})
    void commandsAnswerExactlyAsForAnOfflineFriend(String input) {
        var start = viewer.getLocation();
        hide();
        var hidden = run(viewer, input);
        friends.setTpCooldown(viewer.getUniqueId());
        var hiddenDuringCooldown = run(viewer, input);
        assertThat(friend.nextComponentMessage()).isNull();
        friend.disconnect();
        drainAll();
        var offline = run(viewer, input);

        assertThat(hidden).hasSize(1).isEqualTo(offline);
        assertThat(hiddenDuringCooldown).isEqualTo(offline);
        var typed = input.split(" ")[1];
        var key = input.startsWith("add") ? "social.player.not.online" : "social.friend.not.online";
        assertThat(offline).containsExactly(line(viewer, key, string("player", typed)));
        assertThat(viewer.getLocation()).isEqualTo(start);
    }

    @Test
    void refusedTeleportDoesNotStartTheCooldown() {
        hide();
        run(viewer, "tp Friend");
        assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();
    }

    @Test
    void commandsStillReachTheFriendForThoseWhoSeeThem() {
        hide();
        assertThat(run(witness, "msg Friend hello")).hasSize(1);
        var prefix = Arg.text("prefix", Text.of(messages.key("social.msg.prefix")));
        reply(friend, "social.msg.received", prefix, string("sender", "Witness"), string("message", "hello"));
        assertThat(run(witness, "add Friend"))
            .containsExactly(line(witness, "social.already.friends", string("player", "Friend")));
        assertThat(run(witness, "tp Friend"))
            .containsExactly(line(witness, "social.tp.success", string("player", "Friend")));
        assertThat(witness.getLocation()).isEqualTo(friend.getLocation());
        assertThat(friends.canTeleport(witness.getUniqueId())).isFalse();
    }

    @Test
    void completionOffersOnlyVisiblePlayersButEveryFriend() {
        hide();
        for (String subcommand : List.of("add", "block")) {
            assertThat(suggest(viewer, subcommand)).containsExactly("Witness");
            assertThat(suggest(witness, subcommand)).containsExactlyInAnyOrder("Viewer", "Friend");
        }
        for (String subcommand : List.of("tp", "msg", "remove")) {
            assertThat(suggest(viewer, subcommand)).containsExactly("Friend", "Witness");
        }
    }

    // Blocking

    @ParameterizedTest
    @EnumSource(Absence.class)
    void blockWorksAndKeepsTheNameAsTyped(Absence absence) {
        makeAbsent(absence);
        // Paper finds a cached name whatever its letter case; the mock server does not.
        withServer("getOfflinePlayerIfCached", server.getOfflinePlayer(friend.getUniqueId()), () ->
            assertThat(run(viewer, "block friend")).containsExactly(
                line(viewer, "social.player.blocked", string("player", "friend")), line(viewer, "social.auto.unfriend")));
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(blockedName(viewer)).isEqualTo("friend");
        assertThat(friends.isBlockedBy(viewer.getUniqueId(), friend.getUniqueId())).isTrue();
        assertThat(friends.areFriends(viewer.getUniqueId(), friend.getUniqueId())).isFalse();
        withServer("getOfflinePlayerIfCached", server.getOfflinePlayer(friend.getUniqueId()), () ->
            assertThat(run(viewer, "block friend"))
                .containsExactly(line(viewer, "social.already.blocked", string("player", "friend"))));
        if (absence == Absence.HIDDEN) {
            run(witness, "block friend");
            assertThat(blockedName(witness)).isEqualTo("Friend");
        }
    }

    @Test
    void blockWorksDuringTheFriendsFirstVisit() {
        var newcomer = Mockito.spy(server.addPlayer("Newcomer"));
        Mockito.doReturn(false).when(newcomer).hasPlayedBefore();
        viewer.hidePlayer(hider, newcomer);
        drainAll();
        withServer("getPlayerExact", newcomer, () -> assertThat(run(viewer, "block Newcomer"))
            .containsExactly(line(viewer, "social.player.blocked", string("player", "Newcomer"))));
        assertThat(friends.isBlockedBy(viewer.getUniqueId(), newcomer.getUniqueId())).isTrue();
    }

    @Test
    void blockingAFormerNameStoresTheCurrentOneOnlyForThoseWhoSeeTheFriend() {
        hide();
        // The profile cache still leads from the former name to the player, who is online as Friend.
        var former = Mockito.mock(OfflinePlayer.class);
        Mockito.when(former.getUniqueId()).thenReturn(friend.getUniqueId());
        Mockito.when(former.hasPlayedBefore()).thenReturn(true);
        withServer("getOfflinePlayerIfCached", former, () -> {
            run(viewer, "block Former");
            run(witness, "block Former");
        });
        assertThat(blockedName(viewer)).isEqualTo("Former");
        assertThat(blockedName(witness)).isEqualTo("Friend");
    }

    // Menus

    @Test
    void friendMenuShowsTheSameHeadAsForAnOfflineFriend() {
        hide();
        withPaperProfiles(() -> {
            var hidden = head(menus.openFriends(viewer), viewer);
            var seen = head(menus.openFriends(witness), witness);
            friend.disconnect();
            var offline = head(menus.openFriends(viewer), viewer);

            assertThat(hidden).isEqualTo(offline);
            assertThat(hidden.lore()).startsWith("○ Offline").contains("Right-click: Check availability for private messaging")
                .noneMatch(line -> line.startsWith("World:") || line.startsWith("Mode:") || line.startsWith("Left-click:"));
            assertThat(hidden.profile().uuid()).isEqualTo(friend.getUniqueId());
            assertThat(hidden.profile().name()).isNull();
            assertThat(seen.lore()).startsWith("● Online", "World: " + friend.getWorld().getName(), "Mode: Adventure")
                .contains("Left-click: Teleport to friend", "Right-click: Send private message");
            assertThat(seen.profile().name()).isEqualTo("Friend");
        });
    }

    @Test
    void blacklistMenuShowsTheSameHeadAsForAnOfflinePlayer() {
        for (var blocker : List.of(viewer, witness)) {
            assertThat(friends.addToBlacklist(blocker, friend, null)).isTrue();
        }
        hide();
        withPaperProfiles(() -> {
            var hidden = head(menus.openBlacklist(viewer), viewer);
            var seen = head(menus.openBlacklist(witness), witness);
            friend.disconnect();
            var offline = head(menus.openBlacklist(viewer), viewer);

            assertThat(hidden).isEqualTo(offline);
            assertThat(hidden.profile().uuid()).isEqualTo(friend.getUniqueId());
            assertThat(hidden.profile().name()).isNull();
            assertThat(seen.profile().name()).isEqualTo("Friend");
        });
    }

    @ParameterizedTest
    @EnumSource(Absence.class)
    void menuClicksAnswerAsForAnOfflineFriend(Absence absence) {
        makeAbsent(absence);
        var start = viewer.getLocation();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        click(viewer, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        reply(viewer, "social.friend.not.online", string("player", "Friend"));
        assertThat(session.isOpen()).isTrue();
        assertThat(viewer.getLocation()).isEqualTo(start);
        assertThat(friends.canTeleport(viewer.getUniqueId())).isTrue();

        click(viewer, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        reply(viewer, "social.friend.not.online", string("player", "Friend"));
        assertThat(session.isOpen()).isFalse();
        assertThat(viewer.nextComponentMessage()).isNull();
    }

    @Test
    void menuClicksWorkForThoseWhoSeeTheFriend() {
        hide();
        menus.openFriends(witness);
        time.advanceTicks(1);
        click(witness, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(2);
        reply(witness, "social.msg.use.command", string("player", "Friend"));
        menus.openFriends(witness);
        time.advanceTicks(1);
        click(witness, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        reply(witness, "social.tp.success", string("player", "Friend"));
        assertThat(witness.getLocation()).isEqualTo(friend.getLocation());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void queuedTeleportChecksVisibilityAgain(boolean hideAfterClick) {
        var start = viewer.getLocation();
        var session = menus.openFriends(viewer);
        time.advanceTicks(1);
        click(viewer, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(1);
        assertThat(viewer.getLocation()).as("the teleport is still queued").isEqualTo(start);
        if (hideAfterClick) {
            hide();
        }
        time.advanceTicks(3);
        reply(viewer, hideAfterClick ? "social.friend.not.online" : "social.tp.success", string("player", "Friend"));
        assertThat(viewer.getLocation()).isEqualTo(hideAfterClick ? start : friend.getLocation());
        assertThat(friends.canTeleport(viewer.getUniqueId())).isEqualTo(hideAfterClick);
        assertThat(session.isOpen()).isFalse();
    }

    // Notifications

    @ParameterizedTest
    @EnumSource(value = EventPriority.class, names = "MONITOR", mode = EnumSource.Mode.EXCLUDE)
    void joinNoticeSkipsThoseTheFriendIsHiddenFromWhileJoining(EventPriority priority) {
        server.getPluginManager().registerEvent(PlayerJoinEvent.class, new Listener() { }, priority,
            (listener, event) -> hide(), hider);
        server.getPluginManager().callEvent(new PlayerJoinEvent(friend, Component.empty()));
        reply(witness, "social.friend.online", string("player", "Friend"));
        assertNoMessages();
    }

    @ParameterizedTest
    @EnumSource(value = EventPriority.class, names = "LOWEST", mode = EnumSource.Mode.EXCLUDE)
    void quitNoticeSkipsThoseTheFriendWasHiddenFromUntilLeaving(EventPriority priority) {
        hide();
        server.getPluginManager().registerEvent(PlayerQuitEvent.class, new Listener() { }, priority,
            (listener, event) -> viewer.showPlayer(hider, friend), hider);
        server.getPluginManager().callEvent(
            new PlayerQuitEvent(friend, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        reply(witness, "social.friend.offline", string("player", "Friend"));
        assertNoMessages();
    }

    /** Other plugins may read the names during the same join, so they change no later than before. */
    @Test
    void laterJoinListenersAlreadySeeTheNewNameInPendingRequests() {
        var renamed = new PlayerMock(server, "OldName", UUID.randomUUID());
        assertThat(friends.sendRequest(renamed, viewer)).isTrue();
        renamed.setName("NewName");
        var names = new ArrayList<String>();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.HIGH)
            public void onJoin(PlayerJoinEvent event) {
                names.add(friends.getPendingRequests(viewer.getUniqueId()).getFirst().getSenderName());
            }
        }, hider);
        server.getPluginManager().callEvent(new PlayerJoinEvent(renamed, Component.empty()));
        assertThat(names).containsExactly("NewName");
    }

    // Requests from the hidden player

    @ParameterizedTest
    @EnumSource(Absence.class)
    void aRequestFromTheAbsentPlayerCanStillBeAnswered(Absence absence) {
        friends.removeFriend(viewer, "Friend");
        assertThat(friends.sendRequest(friend, viewer)).isTrue();
        makeAbsent(absence);
        assertThat(run(viewer, "requests")).contains(line(viewer, "social.requests.entry", string("player", "Friend")));
        assertThat(run(viewer, "accept Friend"))
            .containsExactly(line(viewer, "social.friend.added", string("player", "Friend")));
        assertThat(friends.areFriends(viewer.getUniqueId(), friend.getUniqueId())).isTrue();
        assertThat(run(viewer, "remove Friend"))
            .containsExactly(line(viewer, "social.friend.removed", string("player", "Friend")));
    }

    private void makeAbsent(Absence absence) {
        if (absence == Absence.HIDDEN) {
            hide();
        } else {
            friend.disconnect();
        }
        drainAll();
    }

    private void hide() {
        viewer.hidePlayer(hider, friend);
    }

    private PlayerMock join(String name) {
        var offline = new OfflinePlayerMock(name);
        // The background name update of a join writes the blacklist last: see awaitNameUpdates.
        module.getDataOperator(BlacklistData.class)
            .insert(BlacklistData.create(UUID.randomUUID(), offline.getUniqueId(), "Before"));
        var player = offline.join(server);
        player.setOp(true);
        player.setLocale(Locale.US);
        return player;
    }

    /** Lets the joins above finish updating stored names, so that they cannot rename a row of the test. */
    private void awaitNameUpdates() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (module.getDataOperator(BlacklistData.class).getAll().stream()
                .anyMatch(row -> row.getBlockedName().equals("Before"))) {
            assertThat(System.nanoTime()).as("background name update did not run").isLessThan(deadline);
            LockSupport.parkNanos(1_000_000);
            time.advanceTicks(1);
        }
    }

    private void link(PlayerMock first, PlayerMock second) {
        assertThat(friends.sendRequest(first, second)).isTrue();
        assertThat(friends.acceptRequest(second, first.getName())).isTrue();
    }

    private List<Component> run(PlayerMock who, String input) {
        assertThat(server.dispatchCommand(who, "friend " + input)).isTrue();
        time.advanceTicks(2);
        var lines = new ArrayList<Component>();
        for (var line = who.nextComponentMessage(); line != null; line = who.nextComponentMessage()) {
            lines.add(line);
        }
        return lines;
    }

    private List<String> suggest(PlayerMock who, String subcommand) {
        var dispatcher = PaperCommandsMock.INSTANCE.getDispatcherInternal();
        var source = new CommandSourceStackMock(who.getLocation(), who, who);
        return dispatcher.getCompletionSuggestions(dispatcher.parse("friend " + subcommand + " ", source)).join()
            .getList().stream().map(Suggestion::getText).toList();
    }

    private Component line(PlayerMock who, String key, Arg... args) {
        return messages.render(Text.of(messages.key(key), args), who);
    }

    private Component entry(PlayerMock who, String status, String name) {
        return line(who, "social.list.entry", Arg.text("favorite", Text.plain("")),
            Arg.text("status", Text.of(messages.key("social.status." + status))), string("player", name));
    }

    private void reply(PlayerMock who, String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(who, messages.key(key), args);
    }

    private String blockedName(PlayerMock blocker) {
        return friends.getBlacklist(blocker.getUniqueId()).getFirst().getBlockedName();
    }

    private record Head(Component name, List<String> lore, ResolvableProfile profile) { }

    private Head head(GridSession session, PlayerMock who) {
        var icon = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        ItemStack item = itemRenderer.render(icon, who);
        return new Head(item.getData(DataComponentTypes.CUSTOM_NAME),
            icon.lore().stream().map(line -> PlainTextComponentSerializer.plainText()
                .serialize(messages.render(line, who))).toList(),
            item.getData(DataComponentTypes.PROFILE));
    }

    private void click(PlayerMock who, ClickType kind, InventoryAction action) {
        server.getPluginManager().callEvent(new InventoryClickEvent(who.getOpenInventory(),
            InventoryType.SlotType.CONTAINER, 0, kind, action));
    }

    private void drainAll() {
        for (var player : List.of(viewer, witness, friend)) {
            while (player.nextComponentMessage() != null) {
                continue;
            }
        }
    }

    private void assertNoMessages() {
        for (var player : List.of(viewer, witness, friend)) {
            assertThat(player.nextComponentMessage()).as(player.getName()).isNull();
        }
    }

    /** Paper answers {@code createProfile} for an online player's UUID with that player's own profile. */
    private void withPaperProfiles(Runnable body) {
        withServer(call -> {
            if (call.getMethod().getName().equals("createProfile") && call.getArgument(0) instanceof UUID uuid) {
                Player online = server.getPlayer(uuid);
                return online == null ? null : online.getPlayerProfile();
            }
            return null;
        }, body);
    }

    private void withServer(String method, Object result, Runnable body) {
        withServer(call -> call.getMethod().getName().equals(method) ? result : null, body);
    }

    /** Runs {@code body} against the mock server, except where {@code answer} gives a value of its own. */
    private void withServer(org.mockito.stubbing.Answer<Object> answer, Runnable body) {
        try {
            var field = Bukkit.class.getDeclaredField("server");
            field.setAccessible(true);
            field.set(null, Mockito.mock(ServerMock.class, call -> {
                Object own = answer.answer(call);
                if (own != null) {
                    return own;
                }
                try {
                    call.getMethod().setAccessible(true);
                    return call.getMethod().invoke(server, call.getArguments());
                } catch (InvocationTargetException failure) {
                    throw failure.getCause();
                }
            }));
            try {
                body.run();
            } finally {
                field.set(null, server);
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
