package com.ultikits.plugins.social.commands;

import com.mojang.brigadier.suggestion.Suggestion;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.CommandSourceStackMock;
import org.mockbukkit.mockbukkit.command.brigadier.PaperCommandsMock;
import org.mockbukkit.mockbukkit.entity.OfflinePlayerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.Mockito;

import static com.ultikits.ultitools.text.Arg.number;
import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class FriendCommandTest {
    @Autowired private UltiSocial module;
    @Autowired private FriendService friends;
    @Autowired private FriendCommand command;
    @Autowired private Messages messages;
    private ServerMock server;
    private PlayerMock player;
    private PlayerMock target;
    private TestTime time;

    @ConfigureTestBeans
    static void freezeClock(BeanOverrides beans) {
        beans.replace(UltiSocial.class, Clock.class, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    }

    @BeforeEach
    void prepare(ServerMock server) {
        this.server = server;
        this.time = new TestTime(server);
        player = server.addPlayer("Tester");
        target = new OfflinePlayerMock("Target").join(server);
        player.setOp(true);
        target.setOp(true);
        player.setLocale(Locale.US);
        target.setLocale(Locale.US);
        drain(player);
        drain(target);
    }

    @AfterEach
    void disconnect() {
        for (var online : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    @Test
    void staleUnblockDoesNotClaimADeletion() {
        var owner = player.getUniqueId();
        var rows = module.getDataOperator(BlacklistData.class);
        rows.insert(BlacklistData.create(owner, target.getUniqueId(), "Target", null, 1L));
        friends.clearCache(owner);
        rows.delById(friends.getBlacklist(owner).getFirst().getId());
        run(player, "unblock Target");
        reply(player, "social.not.in.blocklist", string("player", "Target"));
        assertThat(friends.getBlacklist(owner)).isEmpty();
    }

    @Test
    void unblockDeletesEveryDuplicateOnlyInTheRequestedDirection() {
        var owner = player.getUniqueId();
        var blocked = target.getUniqueId();
        var rows = module.getDataOperator(BlacklistData.class);
        rows.insert(BlacklistData.create(owner, blocked, "Target", null, 1L));
        rows.insert(BlacklistData.create(owner, blocked, "Target", null, 2L));
        rows.insert(BlacklistData.create(blocked, owner, "Tester", null, 3L));
        friends.clearCache(owner);
        assertThat(friends.getBlacklist(owner)).hasSize(1);
        run(player, "unblock Target");
        reply(player, "social.player.unblocked", string("player", "Target"));
        assertThat(rows.query().where("player_uuid").eq(owner.toString()).list()).isEmpty();
        assertThat(rows.query().where("player_uuid").eq(blocked.toString()).list()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void ambiguousUnblockLeavesBothPlayersBlocked(boolean warmCache) {
        var owner = player.getUniqueId();
        var rows = module.getDataOperator(BlacklistData.class);
        rows.insert(BlacklistData.create(owner, UUID.randomUUID(), "Shared", null, 1L));
        friends.clearCache(owner);
        if (warmCache) {
            assertThat(friends.getBlacklist(owner)).hasSize(1);
        }
        rows.insert(BlacklistData.create(owner, UUID.randomUUID(), "SHARED", null, 2L));
        run(player, "unblock shared");
        reply(player, "social.name.ambiguous", string("player", "shared"));
        assertThat(friends.getBlacklist(owner)).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({"remove shared,false", "tp shared,false", "msg shared hello,false",
                "remove shared,true", "tp shared,true", "msg shared hello,true"})
    void ambiguousFriendCommandRefusesToPickAPlayer(String input, boolean warmCache) {
        var owner = player.getUniqueId();
        var other = server.addPlayer("Other");
        var start = player.getLocation();
        target.teleport(start.clone().add(6, 0, 0));
        other.teleport(start.clone().add(12, 0, 0));
        drain(player);
        drain(target);
        drain(other);
        var rows = module.getDataOperator(FriendshipData.class);
        rows.insert(FriendshipData.create(owner, target.getUniqueId(), "Shared", 1L));
        friends.clearCache(owner);
        if (warmCache) {
            assertThat(friends.getFriends(owner)).hasSize(1);
        }
        rows.insert(FriendshipData.create(owner, other.getUniqueId(), "SHARED", 2L));
        run(player, input);
        time.advanceTicks(2);
        reply(player, "social.name.ambiguous", string("player", "shared"));
        assertThat(friends.getFriends(owner)).hasSize(2);
        assertThat(player.getLocation()).isEqualTo(start);
        assertThat(friends.canTeleport(owner)).isTrue();
        assertThat(target.nextComponentMessage()).isNull();
        assertThat(other.nextComponentMessage()).isNull();
    }

    @Test
    void listAndRequestsDistinguishEmptyFromPopulated() {
        run(player, "list");
        reply(player, "social.list.empty");
        run(player, "requests");
        reply(player, "social.requests.empty");
        run(target, "add Tester");
        reply(target, "social.request.sent", string("player", "Tester"));
        reply(player, "social.request.received", string("player", "Target"));
        run(player, "requests");
        reply(player, "social.requests.header");
        reply(player, "social.requests.entry", string("player", "Target"));
        run(player, "accept Target");
        reply(player, "social.friend.added", string("player", "Target"));
        reply(target, "social.friend.added", string("player", "Tester"));
        friends.toggleFavorite(player.getUniqueId(), "Target");
        PlayerMock offline = server.addPlayer("Offline");
        offline.disconnect();
        module.getDataOperator(FriendshipData.class).insert(FriendshipData.create(player.getUniqueId(), offline.getUniqueId(), "Offline"));
        friends.clearCache(player.getUniqueId());
        drain(player);
        run(player, "list");
        reply(player, "social.list.header", number("count", 2));
        reply(player, "social.list.entry", Arg.text("favorite", text("social.gui.favorite.star")),
            Arg.text("status", text("social.status.online")), string("player", "Target"));
        reply(player, "social.list.entry", Arg.text("favorite", Text.plain("")),
            Arg.text("status", text("social.status.offline")), string("player", "Offline"));
        assertThat(player.nextComponentMessage()).isNull();
        run(player, "remove Target");
        reply(player, "social.friend.removed", string("player", "Target"));
        assertThat(friends.areFriends(player.getUniqueId(), target.getUniqueId())).isFalse();
    }

    @Test
    void addRefusesSelfAndUnavailableNamesAndDenyRemovesOnlyTheRequest() {
        run(player, "add Tester");
        reply(player, "social.cannot.add.self");
        run(player, "add &a<red>");
        reply(player, "social.player.not.online", string("player", "&a<red>"));
        run(target, "add Tester");
        reply(player, "social.request.received", string("player", "Target"));
        run(player, "deny Target");
        reply(player, "social.request.denied", string("player", "Target"));
        assertThat(friends.getPendingRequests(player.getUniqueId())).isEmpty();
        assertThat(friends.areFriends(player.getUniqueId(), target.getUniqueId())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void blockAndUnblockWorkForOnlineAndKnownOfflineFriends(boolean offline) {
        link();
        if (offline) {
            target.disconnect();
            var record = server.getPlayerList().getOfflinePlayer(target.getName());
            assertThat(record.hasPlayedBefore()).isTrue();
            assertThat(record.getUniqueId()).isEqualTo(target.getUniqueId());
        }
        drain(player);
        run(player, "block Target");
        reply(player, "social.player.blocked", string("player", "Target"));
        reply(player, "social.auto.unfriend");
        assertThat(friends.areFriends(player.getUniqueId(), target.getUniqueId())).isFalse();
        assertThat(friends.areFriends(target.getUniqueId(), player.getUniqueId())).isFalse();
        assertThat(friends.isBlockedBy(player.getUniqueId(), target.getUniqueId())).isTrue();
        run(player, "block Target");
        reply(player, "social.already.blocked", string("player", "Target"));
        assertThat(player.nextComponentMessage()).isNull();
        run(player, "unblock Target");
        reply(player, "social.player.unblocked", string("player", "Target"));
        assertThat(friends.isBlockedBy(player.getUniqueId(), target.getUniqueId())).isFalse();
        run(player, "unblock Target");
        reply(player, "social.not.in.blocklist", string("player", "Target"));
    }

    @Test
    void blockingAnOnlineStrangerDoesNotPretendToRemoveAFriendship() {
        run(player, "block Target");
        reply(player, "social.player.blocked", string("player", "Target"));
        assertThat(player.nextComponentMessage()).isNull();
        run(player, "block Tester");
        reply(player, "social.cannot.block.self");
        run(player, "block NeverPlayed01");
        laterReply(player, "social.player.not.exist", string("player", "NeverPlayed01"));
        assertThat(friends.getBlacklist(player.getUniqueId())).hasSize(1);
    }

    @Test
    void blockLooksUpAnUncachedNameOffTheServerThread() throws Exception {
        target.disconnect();
        drain(player);
        try (var lookups = new UncachedNames()) {
            run(player, "block Target");
            laterReply(player, "social.player.blocked", string("player", "Target"));
            run(player, "block Target");
            laterReply(player, "social.already.blocked", string("player", "Target"));
            assertThat(lookups.onServerThread).containsExactly(false, false);
        }
        assertThat(friends.getBlacklist(player.getUniqueId())).singleElement()
            .satisfies(row -> assertThat(row.getBlockedUuid()).isEqualTo(target.getUniqueId().toString()));
    }

    @Test
    void blockingTheFormerNameOfAnOnlinePlayerStoresTheirCurrentName() throws Exception {
        // The profile cache still leads from the former name to the player, who is online as Target.
        var former = Mockito.mock(OfflinePlayer.class);
        Mockito.when(former.getUniqueId()).thenReturn(target.getUniqueId());
        Mockito.when(former.hasPlayedBefore()).thenReturn(true);
        try (var names = new UncachedNames()) {
            names.cached = former;
            run(player, "block Former");
        }
        reply(player, "social.player.blocked", string("player", "Former"));
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(friends.getBlacklist(player.getUniqueId())).singleElement()
            .satisfies(row -> assertThat(row.getBlockedName()).isEqualTo("Target"));
        run(player, "unblock Target");
        reply(player, "social.player.unblocked", string("player", "Target"));
    }

    @Test
    void leavingDuringTheLookupBlocksNobody() throws Exception {
        target.disconnect();
        try (var lookups = new UncachedNames()) {
            lookups.gate.drainPermits();
            run(player, "block Target");
            tickUntil(lookups.started);
            player.disconnect();
            lookups.gate.release();
            tickUntil(lookups.finished);
            // The lookup thread hands its result over just after this signal; give it time to do so.
            for (int i = 0; i < 50; i++) {
                LockSupport.parkNanos(2_000_000);
                time.advanceTicks(1);
            }
        }
        assertThat(friends.getBlacklist(player.getUniqueId())).isEmpty();
    }

    @Test
    void manyPlayersCanBlockACachedNameInTheSameTick() {
        var blockers = new ArrayList<PlayerMock>();
        for (int i = 0; i < 8; i++) {
            var blocker = server.addPlayer("Blocker" + i);
            blocker.setOp(true);
            blockers.add(blocker);
        }
        target.disconnect();
        blockers.forEach(FriendCommandTest::drain);
        blockers.forEach(blocker -> run(blocker, "block Target"));
        assertThat(blockers).allSatisfy(blocker -> {
            reply(blocker, "social.player.blocked", string("player", "Target"));
            assertThat(friends.isBlockedBy(blocker.getUniqueId(), target.getUniqueId())).isTrue();
        });
    }

    @Test
    void teleportAndPrivateMessageRefuseStrangersAndOfflineFriends() {
        run(player, "tp Target");
        reply(player, "social.not.friend", string("player", "Target"));
        run(player, "msg Target message");
        reply(player, "social.msg.only.friend", string("player", "Target"));
        assertThat(target.nextComponentMessage()).isNull();
        link();
        target.disconnect();
        drain(player);
        run(player, "tp Target");
        reply(player, "social.friend.not.online", string("player", "Target"));
        run(player, "msg Target message");
        reply(player, "social.friend.not.online", string("player", "Target"));
    }

    @Test
    void teleportSuccessSetsCooldownAndSecondAttemptDoesNotMove() {
        link();
        target.teleport(target.getLocation().add(6, 0, 0));
        run(player, "tp Target");
        time.advanceTicks(2);
        reply(player, "social.tp.success", string("player", "Target"));
        assertThat(player.getLocation()).isEqualTo(target.getLocation());
        target.teleport(target.getLocation().add(8, 0, 0));
        var landed = player.getLocation();
        run(player, "tp Target");
        reply(player, "social.tp.cooldown", number("seconds", 30));
        time.advanceTicks(2);
        assertThat(player.getLocation()).isEqualTo(landed);
    }

    @Test
    void helpAndMenusDispatchThroughTheRegisteredCommand(com.ultikits.ultitools.testkit.ui.TestDialogs dialogs) {
        run(player, "help");
        for (String suffix : List.of("title", "friend", "list", "add", "accept", "deny", "remove", "tp", "msg",
                "requests", "block.title", "block.command", "unblock", "blocklist")) {
            reply(player, "social.help." + suffix);
        }
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(server.dispatchCommand(player, "friend")).isTrue();
        var steps = new com.ultikits.plugins.social.gui.DialogSteps(dialogs, time, player);
        steps.settle();
        assertThat(dialogs.current(player).orElseThrow().title()).contains("Friend List");
        run(player, "blocklist");
        steps.settle();
        assertThat(steps.layout().lines()).contains("Your blacklist is empty");
    }

    @Test
    void completionUsesOnlinePlayersPendingRequestsFriendsAndBlockedPlayers() {
        assertThat(complete("friend add T")).containsExactly("Target");
        assertThat(command.suggest(player, "friend", new String[]{"add", "tAr"})).containsExactly("Target");
        assertThat(command.suggest(player, "friend", new String[]{"block", ""})).containsExactly("Target");
        assertThat(command.suggest(player, "friend", new String[]{"block", null})).containsExactly("Target");
        assertThat(friends.sendRequest(target, player)).isTrue();
        for (String subcommand : List.of("accept", "deny")) {
            assertThat(command.suggest(player, "friend", new String[]{subcommand, ""})).containsExactly("Target");
        }
        assertThat(friends.acceptRequest(player, "Target")).isTrue();
        for (String subcommand : List.of("remove", "tp", "msg")) {
            assertThat(command.suggest(player, "friend", new String[]{subcommand, ""})).containsExactly("Target");
        }
        assertThat(friends.addToBlacklist(player, target, null)).isTrue();
        assertThat(command.suggest(player, "friend", new String[]{"unblock", "T"})).containsExactly("Target");
        assertThat(command.suggest(player, "friend", new String[]{"msg", "Target", ""})).isEmpty();
        assertThat(command.suggest(player, "friend", new String[]{"xyz", ""})).isEmpty();
        assertThat(command.suggest(server.getConsoleSender(), "friend", new String[]{"add", ""})).isEmpty();
    }

    private List<String> complete(String input) {
        var dispatcher = PaperCommandsMock.INSTANCE.getDispatcherInternal();
        var source = new CommandSourceStackMock(player.getLocation(), player, player);
        return dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).join().getList().stream()
            .map(Suggestion::getText).toList();
    }

    private void link() {
        assertThat(friends.sendRequest(player, target)).isTrue();
        assertThat(friends.acceptRequest(target, player.getName())).isTrue();
        drain(player);
        drain(target);
    }

    private void run(PlayerMock who, String input) {
        assertThat(server.dispatchCommand(who, "friend " + input)).isTrue();
    }

    private Text text(String key) {
        return Text.of(messages.key(key));
    }

    private void reply(PlayerMock who, String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(who, messages.key(key), args);
    }

    /** Waits for the reply of a command whose lookup leaves the server thread. */
    private void laterReply(PlayerMock who, String key, Arg... args) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        Component message = who.nextComponentMessage();
        while (message == null) {
            assertThat(System.nanoTime()).as("no reply for %s", key).isLessThan(deadline);
            LockSupport.parkNanos(1_000_000);
            time.advanceTicks(1);
            message = who.nextComponentMessage();
        }
        assertThat(message).isEqualTo(messages.render(Text.of(messages.key(key), args), who));
    }

    private void tickUntil(Semaphore signal) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!signal.tryAcquire()) {
            assertThat(System.nanoTime()).isLessThan(deadline);
            LockSupport.parkNanos(1_000_000);
            time.advanceTicks(1);
        }
    }

    private static void drain(PlayerMock who) {
        while (who.nextComponentMessage() != null) {
            continue;
        }
    }

    /** Makes every offline name miss Paper's profile cache and records which thread looks it up. */
    private final class UncachedNames implements AutoCloseable {
        private final List<Boolean> onServerThread = new CopyOnWriteArrayList<>();
        private final Semaphore gate = new Semaphore(100);
        private final Semaphore started = new Semaphore(0);
        private final Semaphore finished = new Semaphore(0);
        private OfflinePlayer cached;
        private final Field field = Bukkit.class.getDeclaredField("server");

        private UncachedNames() throws ReflectiveOperationException {
            field.setAccessible(true);
            field.set(null, Mockito.mock(ServerMock.class, call -> {
                var method = call.getMethod();
                if (method.getName().equals("getOfflinePlayerIfCached")) {
                    return cached;
                }
                boolean lookup = method.getName().equals("getOfflinePlayer") && call.getArgument(0) instanceof String;
                if (lookup) {
                    onServerThread.add(server.isPrimaryThread());
                    started.release();
                    assertThat(gate.tryAcquire(10, TimeUnit.SECONDS)).isTrue();
                }
                try {
                    method.setAccessible(true);
                    return method.invoke(server, call.getArguments());
                } catch (InvocationTargetException failure) {
                    throw failure.getCause();
                } finally {
                    if (lookup) {
                        finished.release();
                    }
                }
            }));
        }

        @Override
        public void close() throws IllegalAccessException {
            field.set(null, server);
        }
    }
}
