package com.ultikits.plugins.social.service;

import com.mojang.brigadier.suggestion.Suggestion;
import com.ultikits.plugins.social.SocialTestLog;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.plugins.social.util.ConsoleText;
import com.ultikits.ultitools.abstracts.data.BaseDataEntity;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.exceptions.ErrorCode;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.item.DataPatch;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.GridSlot;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.CommandSourceStackMock;
import org.mockbukkit.mockbukkit.command.brigadier.PaperCommandsMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.AdditionalAnswers;
import org.mockito.ArgumentCaptor;
import org.mockito.invocation.InvocationOnMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A player who changed their name joins again (UltiKits/UltiSocial#108). */
@UltiToolsTest(UltiSocial.class)
class RenamedPlayerTest {
    @Autowired private UltiSocial module;
    @Autowired private FriendService friends;
    @Autowired private SocialMenus menus;
    @Autowired private Messages messages;
    private final UUID renamed = UUID.randomUUID();
    private final Semaphore lookedUp = new Semaphore(0);
    private final AtomicBoolean usedServerThread = new AtomicBoolean();
    private ServerMock server;
    private TestTime time;
    private PlayerMock owner;
    private DataOperator<FriendshipData> friendRows;
    private DataOperator<BlacklistData> blockRows;
    /** What the service talks to: the real tables, observed. */
    private DataOperator<FriendshipData> friendTable;
    private DataOperator<BlacklistData> blockTable;
    private SocialTestLog log;

    @BeforeEach
    void prepare(ServerMock server) throws Exception {
        this.server = server;
        time = new TestTime(server);
        log = new SocialTestLog();
        owner = server.addPlayer("Owner");
        owner.setOp(true);
        owner.setLocale(Locale.US);
        friendRows = module.getDataOperator(FriendshipData.class);
        blockRows = module.getDataOperator(BlacklistData.class);
        // The module's tables outlive one test.
        friendRows.getAll().forEach(row -> friendRows.delById(row.getId()));
        blockRows.getAll().forEach(row -> blockRows.delById(row.getId()));
        friendTable = observe("dataOperator", friendRows);
        blockTable = observe("blacklistDataOperator", blockRows);
        doAnswer(call -> {
            if (!Bukkit.isPrimaryThread()) {
                lookedUp.release();
            }
            return blockRows.query();
        }).when(blockTable).query();
    }

    @AfterEach
    void finish() {
        log.close();
        for (var online : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    @Test
    void friendCommandsCompletionAndMenuUseTheNewName() {
        befriend("OldName");
        assertThat(friends.getFriends(owner.getUniqueId())).hasSize(1);

        var player = join("NewName");

        assertThat(suggest("friend msg ")).containsExactly("NewName");
        var session = menus.openFriends(owner);
        assertThat(headName(session)).contains("NewName");
        session.close();
        drain(owner);
        drain(player);
        owner.performCommand("friend msg NewName hello");
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage())).contains("hello");
        drain(owner);
        player.teleport(owner.getLocation().add(5, 0, 5));
        owner.performCommand("friend tp NewName");
        reply("social.tp.success", string("player", "NewName"));
        owner.performCommand("friend msg OldName hello");
        reply("social.msg.only.friend", string("player", "OldName"));
        owner.performCommand("friend remove NewName");
        assertThat(friendRows.getAll()).isEmpty();
    }

    @Test
    void unblockCompletionAndMenuUseTheNewName() {
        block("OldName");
        assertThat(friends.getBlacklist(owner.getUniqueId())).hasSize(1);

        join("NewName");

        assertThat(suggest("friend unblock ")).containsExactly("NewName");
        var session = menus.openBlacklist(owner);
        assertThat(headName(session)).contains("NewName");
        session.close();
        drain(owner);
        owner.performCommand("friend unblock OldName");
        reply("social.not.in.blocklist", string("player", "OldName"));
        owner.performCommand("friend unblock NewName");
        reply("social.player.unblocked", string("player", "NewName"));
        assertThat(blockRows.getAll()).isEmpty();
    }

    @Test
    void everyOwnersRowsAndDuplicatesAreUpdatedAndNothingElse() {
        var other = UUID.randomUUID();
        var stranger = UUID.randomUUID();
        friendRows.insert(FriendshipData.create(owner.getUniqueId(), renamed, "OldName", 1L));
        friendRows.insert(FriendshipData.create(owner.getUniqueId(), renamed, "OldName", 2L));
        friendRows.insert(FriendshipData.create(other, renamed, "OldName", 3L));
        friendRows.insert(FriendshipData.create(renamed, owner.getUniqueId(), "Owner", 4L));
        friendRows.insert(FriendshipData.create(owner.getUniqueId(), stranger, "OldName", 5L));

        join("NewName");

        assertThat(friendRows.getAll()).allSatisfy(row -> assertThat(row.getFriendName()).isEqualTo(
            row.getFriendUuid().equals(renamed.toString()) ? "NewName"
                : row.getFriendUuid().equals(stranger.toString()) ? "OldName" : "Owner")).hasSize(5);
    }

    @Test
    void anUnchangedNameWritesNothing() {
        befriend("SameName");
        block("SameName");
        var cached = friends.getFriends(owner.getUniqueId());

        join("SameName");

        verify(friendTable, never()).update(anyString(), any(), any());
        verify(blockTable, never()).update(anyString(), any(), any());
        assertThat(friends.getFriends(owner.getUniqueId())).isSameAs(cached);
    }

    @Test
    void aChangeOfLetterCaseIsStoredToo() {
        befriend("samename");
        join("SameName");
        assertThat(friendRows.getAll()).singleElement()
            .satisfies(row -> assertThat(row.getFriendName()).isEqualTo("SameName"));
    }

    @Test
    void tableAccessStaysOffTheServerThread() {
        befriend("OldName");
        block("OldName");
        observeThread(friendTable, friendRows);
        observeThread(blockTable, blockRows);
        // The friend list and the blacklist are cached, so the online notice reads nothing either.
        friends.getFriends(owner.getUniqueId());
        friends.getBlacklist(owner.getUniqueId());
        usedServerThread.set(false);

        join("NewName");

        assertThat(friendRows.getAll()).allSatisfy(row -> assertThat(row.getFriendName()).isEqualTo("NewName"));
        assertThat(blockRows.getAll()).allSatisfy(row -> assertThat(row.getBlockedName()).isEqualTo("NewName"));
        assertThat(usedServerThread).isFalse();
    }

    @Test
    void aFriendshipOrBlockRemovedBeforeTheWriteIsNotBroughtBack() {
        befriend("OldName");
        block("OldName");
        doAnswer(call -> {
            friendRows.delById(call.getArgument(2));
            return forward(friendRows, call);
        }).when(friendTable).update(anyString(), any(), any());
        doAnswer(call -> {
            blockRows.delById(call.getArgument(2));
            return forward(blockRows, call);
        }).when(blockTable).update(anyString(), any(), any());

        join("NewName");

        verify(friendTable).update(anyString(), any(), any());
        verify(blockTable).update(anyString(), any(), any());
        assertThat(friendRows.getAll()).isEmpty();
        assertThat(blockRows.getAll()).isEmpty();
    }

    @Test
    void aNicknameAndFavoriteSavedBeforeTheWriteAreKept() {
        befriend("OldName");
        doAnswer(call -> {
            friendRows.update("nickname", "Buddy", call.getArgument(2));
            friendRows.update("favorite", true, call.getArgument(2));
            return forward(friendRows, call);
        }).when(friendTable).update(anyString(), any(), any());

        join("NewName");

        assertThat(friendRows.getAll()).singleElement().satisfies(row -> {
            assertThat(row.getFriendName()).isEqualTo("NewName");
            assertThat(row.getNickname()).isEqualTo("Buddy");
            assertThat(row.isFavorite()).isTrue();
        });
    }

    @Test
    void aFailedWriteWarnsOnceAndTheNextJoinTriesAgain() {
        befriend("OldName");
        doAnswer(call -> {
            lookedUp.release();
            throw new DataAccessException(ErrorCode.DATA_OPERATION_FAILED, "down");
        }).when(friendTable).update(anyString(), any(), any());

        var player = join("NewName");

        assertThat(player.isOnline()).isTrue();
        var warning = ConsoleText.render(messages, "social.log.name.update.failed", Arg.string("player", "NewName"));
        assertThat(log.messages(Level.WARNING)).containsExactly(warning);
        assertThat(friendRows.getAll().getFirst().getFriendName()).isEqualTo("OldName");

        player.disconnect();
        doAnswer(call -> forward(friendRows, call)).when(friendTable).update(anyString(), any(), any());
        join("NewName");
        assertThat(friendRows.getAll().getFirst().getFriendName()).isEqualTo("NewName");
        assertThat(log.messages(Level.WARNING)).containsExactly(warning);
    }

    @Test
    void aNameAlreadyUpdatedByAnotherServerRefreshesTheCachedList() {
        befriend("OldName");
        assertThat(friends.getFriends(owner.getUniqueId())).hasSize(1);
        friendRows.update("friend_name", "NewName", friendRows.getAll().getFirst().getId());

        join("NewName");

        assertThat(friends.getFriends(owner.getUniqueId()).getFirst().getFriendName()).isEqualTo("NewName");
        verify(friendTable, never()).update(anyString(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aPendingRequestFollowsTheNewName(boolean accept) {
        var sender = join("OldName");
        assertThat(friends.sendRequest(sender, owner)).isTrue();
        sender.disconnect();
        join("NewName");
        drain(owner);

        assertThat(suggest("friend accept ")).containsExactly("NewName");
        owner.performCommand("friend " + (accept ? "accept" : "deny") + " NewName");

        assertThat(friends.getPendingRequests(owner.getUniqueId())).isEmpty();
        assertThat(friends.areFriends(owner.getUniqueId(), renamed)).isEqualTo(accept);
        if (accept) {
            assertThat(friends.getFriends(owner.getUniqueId()).getFirst().getFriendName()).isEqualTo("NewName");
        }
    }

    @Test
    void aNewOwnerOfTheOldNameIsNeverMistakenForTheRenamedFriend() {
        befriend("Shared");
        var newcomer = new PlayerMock(server, "Shared", UUID.randomUUID());
        server.addPlayer(newcomer);
        settle();
        friendRows.insert(FriendshipData.create(owner.getUniqueId(), newcomer.getUniqueId(), "Shared", 2L));
        drain(owner);
        drain(newcomer);

        // Both rows carry the same name until the renamed friend joins: nobody is chosen.
        owner.performCommand("friend msg Shared hello");
        reply("social.name.ambiguous", string("player", "Shared"));
        owner.performCommand("friend remove Shared");
        reply("social.name.ambiguous", string("player", "Shared"));
        assertThat(newcomer.nextComponentMessage()).isNull();
        assertThat(friendRows.getAll()).hasSize(2);

        join("Moved");
        drain(owner);
        owner.performCommand("friend remove Shared");
        assertThat(friendRows.getAll()).singleElement()
            .satisfies(row -> assertThat(row.getFriendUuid()).isEqualTo(renamed.toString()));
    }

    @Test
    void unloadingDuringTheUpdateAddsNoFailureToTheLog() throws Exception {
        befriend("OldName");
        var background = mock(TaskContext.class);
        var serverThread = mock(TaskContext.class);
        var unloading = mock(Scheduler.class);
        when(unloading.async()).thenReturn(background);
        when(unloading.global()).thenReturn(serverThread);
        when(serverThread.run(any())).thenThrow(new RejectedExecutionException("unloaded"));
        var field = FriendService.class.getDeclaredField("scheduler");
        field.setAccessible(true);
        var real = field.get(friends);
        field.set(friends, unloading);
        try {
            friends.updateStoredNames(new PlayerMock(server, "NewName", renamed));
            var update = ArgumentCaptor.forClass(Runnable.class);
            verify(background).run(update.capture());
            assertThatCode(update.getValue()::run).doesNotThrowAnyException();
        } finally {
            field.set(friends, real);
        }
        verify(serverThread).run(any());
        assertThat(friendRows.getAll().getFirst().getFriendName()).isEqualTo("NewName");
    }

    private void befriend(String storedName) {
        friendRows.insert(FriendshipData.create(owner.getUniqueId(), renamed, storedName, 1L));
    }

    private void block(String storedName) {
        blockRows.insert(BlacklistData.create(owner.getUniqueId(), renamed, storedName, null, 1L));
    }

    private PlayerMock join(String name) {
        var player = new PlayerMock(server, name, renamed);
        player.setLocale(Locale.US);
        server.addPlayer(player);
        settle();
        return player;
    }

    /** Waits for the background pass (its last step, or a prescribed failure), then lets it hand over. */
    private void settle() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!lookedUp.tryAcquire()) {
            assertThat(System.nanoTime()).as("background name update did not run").isLessThan(deadline);
            LockSupport.parkNanos(1_000_000);
            time.advanceTicks(1);
        }
        for (int i = 0; i < 50; i++) {
            LockSupport.parkNanos(2_000_000);
            time.advanceTicks(1);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T observe(String fieldName, T real) throws Exception {
        var field = FriendService.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        T observed = (T) mock(DataOperator.class, AdditionalAnswers.delegatesTo(real));
        field.set(friends, observed);
        return observed;
    }

    private <T extends BaseDataEntity<String>> void observeThread(
            DataOperator<T> table, DataOperator<T> rows) {
        doAnswer(call -> {
            usedServerThread.compareAndSet(false, Bukkit.isPrimaryThread());
            if (!Bukkit.isPrimaryThread() && table == (Object) blockTable) {
                lookedUp.release();
            }
            return rows.query();
        }).when(table).query();
        doAnswer(call -> {
            usedServerThread.compareAndSet(false, Bukkit.isPrimaryThread());
            return forward(rows, call);
        }).when(table).update(anyString(), any(), any());
    }

    private static Object forward(DataOperator<?> rows, InvocationOnMock call) {
        rows.update(call.getArgument(0), call.getArgument(1), call.getArgument(2));
        return null;
    }

    private static String headName(GridSession session) {
        var name = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon().patches().stream()
            .filter(patch -> patch.type().equals(DataComponentTypes.CUSTOM_NAME)).findFirst().orElseThrow();
        return PlainTextComponentSerializer.plainText().serialize((Component) ((DataPatch.Assign<?>) name).value());
    }

    private List<String> suggest(String input) {
        var dispatcher = PaperCommandsMock.INSTANCE.getDispatcherInternal();
        var source = new CommandSourceStackMock(owner.getLocation(), owner, owner);
        return dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).join().getList().stream()
            .map(Suggestion::getText).toList();
    }

    private void reply(String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(owner, messages.key(key), arguments);
    }

    private static void drain(PlayerMock who) {
        while (who.nextComponentMessage() != null) {
            continue;
        }
    }
}
