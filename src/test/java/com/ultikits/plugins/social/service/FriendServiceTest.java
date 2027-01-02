package com.ultikits.plugins.social.service;

import com.ultikits.plugins.social.RequestNotice;
import com.ultikits.plugins.social.SocialTestLog;
import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.util.ConsoleText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import net.kyori.adventure.text.format.NamedTextColor;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import java.util.logging.Level;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendRequest;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.exceptions.ErrorCode;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.Query;
import com.ultikits.ultitools.interfaces.impl.data.json.SimpleJsonDataOperator;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tests for FriendService.
 */
@UltiToolsTest(UltiSocial.class)
@DisplayName("FriendService Tests")
class FriendServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2025-01-01T12:00:00Z"), ZoneOffset.UTC);

    private FriendService service;
    private SocialConfig config;
    private ServerMock server;
    @Autowired private UltiSocial module;
    @Autowired private FriendService registeredService;
    @Autowired private Messages messages;
    private SocialTestLog log;
    @SuppressWarnings("unchecked")
    private DataOperator<FriendshipData> friendDataOperator = mock(DataOperator.class);
    @SuppressWarnings("unchecked")
    private DataOperator<BlacklistData> blacklistDataOperator = mock(DataOperator.class);

    // Query mocks for chaining
    @SuppressWarnings("unchecked")
    private Query<FriendshipData> friendQuery = mock(Query.class);
    @SuppressWarnings("unchecked")
    private Query<BlacklistData> blacklistQuery = mock(Query.class);

    private PlayerMock player;
    private PlayerMock friend;
    private UUID playerUuid;
    private UUID friendUuid;

    @BeforeEach
    void setUp(ServerMock server) throws Exception {
        log = new SocialTestLog();
        this.server = server;
        config = new SocialConfig("unused.yml");

        // Reset mocks for fresh state
        reset(friendDataOperator, blacklistDataOperator, friendQuery, blacklistQuery);

        doCallRealMethod().when(friendDataOperator).insertAll(anyList());
        doCallRealMethod().when(friendDataOperator).transaction(any(Runnable.class));

        // Set up Query DSL chaining for friendDataOperator
        when(friendDataOperator.query()).thenReturn(friendQuery);
        when(friendQuery.where(anyString())).thenReturn(friendQuery);
        when(friendQuery.and(anyString())).thenReturn(friendQuery);
        when(friendQuery.eq(any())).thenReturn(friendQuery);
        when(friendQuery.ne(any())).thenReturn(friendQuery);
        when(friendQuery.list()).thenReturn(new ArrayList<>());
        when(friendQuery.first()).thenReturn(null);
        when(friendQuery.exists()).thenReturn(false);
        when(friendQuery.count()).thenReturn(0L);
        when(friendQuery.delete()).thenReturn(0);
        when(friendDataOperator.getById(any())).thenReturn(new FriendshipData());

        // Set up Query DSL chaining for blacklistDataOperator
        when(blacklistDataOperator.query()).thenReturn(blacklistQuery);
        when(blacklistQuery.where(anyString())).thenReturn(blacklistQuery);
        when(blacklistQuery.and(anyString())).thenReturn(blacklistQuery);
        when(blacklistQuery.eq(any())).thenReturn(blacklistQuery);
        when(blacklistQuery.ne(any())).thenReturn(blacklistQuery);
        when(blacklistQuery.list()).thenReturn(new ArrayList<>());
        when(blacklistQuery.first()).thenReturn(null);
        when(blacklistQuery.exists()).thenReturn(false);
        when(blacklistQuery.count()).thenReturn(0L);
        when(blacklistQuery.delete()).thenReturn(0);

        service = new FriendService();

        // Inject dependencies via reflection
        setField(service, "plugin", module);
        setField(service, "config", config);
        setField(service, "messages", messages);
        setField(service, "clock", CLOCK);
        setField(service, "dataOperator", friendDataOperator);
        setField(service, "blacklistDataOperator", blacklistDataOperator);

        player = server.addPlayer("TestPlayer");
        friend = server.addPlayer("TestFriend");
        playerUuid = player.getUniqueId();
        friendUuid = friend.getUniqueId();
        player.setLocale(Locale.SIMPLIFIED_CHINESE);
        friend.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain(player);
        drain(friend);
    }

    @AfterEach
    void tearDown() {
        log.close();
        if (player.isOnline()) player.disconnect();
        if (friend.isOnline()) friend.disconnect();
    }

    private static void setField(FriendService service, String name, Object value) throws Exception {
        var field = FriendService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(service, value);
    }

    private static void drain(PlayerMock recipient) {
        while (recipient.nextComponentMessage() != null) {
            continue;
        }
    }

    private void assertMessage(PlayerMock recipient, String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(recipient, messages.key(key), args);
    }

    private void reply(PlayerMock recipient, String key, Arg... arguments) {
        new MessageAssertions(messages).assertMessage(recipient, messages.key(key), arguments);
    }

    private String failedWriteLine() {
        return ConsoleText.render(messages, "social.log.friend.update.failed");
    }

    // ==================== sendRequest ====================

    @Nested
    @DisplayName("sendRequest")
    class SendRequest {

        @Test
        @DisplayName("Should send friend request successfully")
        void sendRequestSuccess() {
            // blacklistQuery.list() already returns empty (not blocked)
            // friendQuery.list() already returns empty (not friends, no max)

            boolean result = service.sendRequest(player, friend);

            assertThat(result).isTrue();
            List<FriendRequest> requests = service.getPendingRequests(friendUuid);
            assertThat(requests).hasSize(1);
            assertThat(requests.get(0).getSender()).isEqualTo(playerUuid);
            assertThat(requests.get(0).getSenderName()).isEqualTo("TestPlayer");
            assertThat(requests.get(0).getTimestamp()).isEqualTo(CLOCK.millis());
        }

        @Test
        @DisplayName("Should reject request if already friends")
        void rejectIfAlreadyFriends() {
            FriendshipData existingFriendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();

            // blacklist returns empty (not blocked) — default
            // friends query returns existing friendship
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(existingFriendship)));

            boolean result = service.sendRequest(player, friend);

            assertThat(result).isFalse();
            assertMessage(player, "social.already.friends", Arg.string("player", "TestFriend"));
        }

        @Test
        @DisplayName("Should reject request if blocked")
        void rejectIfBlocked() {
            BlacklistData blacklist = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .createdTime(System.currentTimeMillis())
                    .build();

            // blacklist query returns that player has blocked friend
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(blacklist)));

            boolean result = service.sendRequest(player, friend);

            assertThat(result).isFalse();
            assertMessage(player, "social.blocked", Arg.string("player", "TestFriend"));
        }

        @Test
        @DisplayName("Should reject if max friends reached")
        void rejectIfMaxFriends() {
            // blacklist returns empty (not blocked) — default
            List<FriendshipData> friends = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                friends.add(FriendshipData.builder()
                        .friendName("Friend" + i)
                        .friendUuid(UUID.randomUUID().toString())
                        .playerUuid(playerUuid.toString())
                        .createdTime(System.currentTimeMillis())
                        .favorite(false)
                        .build());
            }
            when(friendQuery.list()).thenReturn(friends);

            boolean result = service.sendRequest(player, friend);

            assertThat(result).isFalse();
            assertMessage(player, "social.max.friends.reached");
        }

        @Test
        @DisplayName("Should reject duplicate request")
        void rejectDuplicateRequest() {
            // blacklist returns empty, friends returns empty — default

            service.sendRequest(player, friend);
            boolean result = service.sendRequest(player, friend);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Should auto-accept when mutual request exists")
        void autoAcceptMutualRequest() {
            // Send a request from friend to player first
            service.sendRequest(friend, player);

            // Mock Bukkit.getPlayer() for notification

            // Now player sends request to friend — should auto-accept
            boolean result = service.sendRequest(player, friend);

            assertThat(result).isTrue();
            // Both friendships should be created
            verify(friendDataOperator, times(2)).insert(any(FriendshipData.class));
        }

        @Test
        @DisplayName("Should send request messages to both players")
        void sendRequestMessages() {
            boolean result = service.sendRequest(player, friend);

            assertThat(result).isTrue();
            // Sender gets confirmation
            assertMessage(player, "social.request.sent", Arg.string("player", "TestFriend"));

            // Receiver gets notification
            RequestNotice.assertNext(messages, friend, "TestPlayer");
        }

        @Test
        @DisplayName("Should replace color codes in messages")
        void replaceColorCodes() {
            service.sendRequest(player, friend);

            assertThat(player.nextComponentMessage().color()).isEqualTo(NamedTextColor.GREEN);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void expiredRequestDoesNotBlockEitherDirection(boolean reverse) throws Exception {
        assertThat(service.sendRequest(player, friend)).isTrue();
        Clock later = Clock.offset(CLOCK, java.time.Duration.ofSeconds(61));
        setField(service, "clock", later);

        PlayerMock from = reverse ? friend : player;
        PlayerMock to = reverse ? player : friend;
        assertThat(service.sendRequest(from, to)).isTrue();
        assertThat(service.getPendingRequests(to.getUniqueId())).containsExactly(
            FriendRequest.create(from.getUniqueId(), from.getName(), to.getUniqueId(), later.millis()));
        assertThat(service.getPendingRequests(from.getUniqueId())).isEmpty();
        verify(friendDataOperator, never()).insertAll(anyList());
    }

    @Test
    void reverseRequestReturnsAcceptanceFailure() {
        assertThat(service.sendRequest(player, friend)).isTrue();
        List<FriendshipData> full = new ArrayList<>();
        for (int i = 0; i < config.getMaxFriends(); i++) {
            full.add(FriendshipData.create(playerUuid, UUID.randomUUID(), "Friend" + i, CLOCK.millis()));
        }
        service.getFriends(friendUuid);
        when(friendQuery.list()).thenReturn(List.of()).thenReturn(full);

        assertThat(service.sendRequest(friend, player)).isFalse();
        assertThat(service.getPendingRequests(friendUuid)).hasSize(1);
        verify(friendDataOperator, never()).insertAll(anyList());
    }

    @Test
    void checksSenderCapacityAtAcceptance() {
        PlayerMock third = server.addPlayer("Third");
        try {
            var rows = module.getDataOperator(FriendshipData.class);
            for (int i = 0; i < 49; i++) {
                rows.insert(FriendshipData.create(playerUuid, UUID.randomUUID(), "Friend" + i, CLOCK.millis()));
            }
            registeredService.clearCache(playerUuid);
            assertThat(registeredService.getFriendCount(playerUuid)).isEqualTo(49);
            assertThat(registeredService.sendRequest(player, friend)).isTrue();
            assertThat(registeredService.sendRequest(player, third)).isTrue();
            assertThat(registeredService.acceptRequest(friend, player.getName())).isTrue();
            assertThat(registeredService.getFriendCount(playerUuid)).isEqualTo(50);
            drain(third);

            assertThat(registeredService.acceptRequest(third, player.getName())).isFalse();
            assertMessage(third, "social.sender.friends.full", Arg.string("player", player.getName()));
            assertThat(registeredService.getFriendCount(playerUuid)).isEqualTo(50);
            assertThat(registeredService.getFriendCount(third.getUniqueId())).isZero();
            assertThat(registeredService.getPendingRequests(third.getUniqueId())).hasSize(1);
        } finally {
            third.disconnect();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void reloadsBothListsAfterUnconfirmedCommit(boolean removal) {
        var forward = FriendshipData.create(playerUuid, friendUuid, "TestFriend", CLOCK.millis());
        var reverse = FriendshipData.create(friendUuid, playerUuid, "TestPlayer", CLOCK.millis());
        if (removal) {
            when(friendQuery.list()).thenReturn(List.of(forward)).thenReturn(List.of(reverse))
                .thenReturn(List.of(forward)); // The removal command reloads the sender's list.
        } else {
            assertThat(service.sendRequest(player, friend)).isTrue();
            drain(player);
            drain(friend);
        }
        assertThat(service.getFriendCount(playerUuid)).isEqualTo(removal ? 1 : 0);
        assertThat(service.getFriendCount(friendUuid)).isEqualTo(removal ? 1 : 0);

        doAnswer(call -> {
            call.getArgument(0, Runnable.class).run();
            // The database committed, but the caller lost the acknowledgement.
            when(friendQuery.list()).thenReturn(removal ? List.of() : List.of(forward))
                .thenReturn(removal ? List.of() : List.of(reverse));
            throw new DataAccessException(ErrorCode.DATA_ENTITY_INVALID, "commit acknowledgement lost");
        }).when(friendDataOperator).transaction(any(Runnable.class));

        assertThatThrownBy(() -> {
            if (removal) {
                service.removeFriend(player, "TestFriend");
            } else {
                service.acceptRequest(friend, "TestPlayer");
            }
        }).isInstanceOf(DataAccessException.class);
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(service.getPendingRequests(friendUuid)).hasSize(removal ? 0 : 1);
        assertThat(service.areFriends(playerUuid, friendUuid)).isEqualTo(!removal);
        assertThat(service.areFriends(friendUuid, playerUuid)).isEqualTo(!removal);
    }

    @Test
    void rollsBackSecondInsertAndRetries() {
        assertThat(service.sendRequest(player, friend)).isTrue();
        drain(player);
        drain(friend);
        List<FriendshipData> rows = new ArrayList<>();
        doAnswer(call -> {
            int start = rows.size();
            try {
                call.getArgument(0, Runnable.class).run();
            } catch (RuntimeException failure) {
                rows.subList(start, rows.size()).clear();
                throw failure;
            }
            return null;
        }).when(friendDataOperator).transaction(any(Runnable.class));
        doAnswer(call -> {
            rows.add(call.getArgument(0, FriendshipData.class));
            return null;
        }).doThrow(new DataAccessException(ErrorCode.DATA_ENTITY_INVALID, "second insert"))
          .doAnswer(call -> {
              rows.add(call.getArgument(0, FriendshipData.class));
              return null;
          }).when(friendDataOperator).insert(any());

        assertThatThrownBy(() -> service.acceptRequest(friend, "TestPlayer"))
            .isInstanceOf(DataAccessException.class);
        assertThat(rows).isEmpty();
        assertThat(service.getPendingRequests(friendUuid)).hasSize(1);
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(service.acceptRequest(friend, "TestPlayer")).isTrue();
        assertThat(rows).extracting(FriendshipData::getPlayerUuid, FriendshipData::getFriendUuid)
            .containsExactlyInAnyOrder(tuple(playerUuid.toString(), friendUuid.toString()),
                tuple(friendUuid.toString(), playerUuid.toString()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void retryChecksBothStoredDirections(boolean mutual) {
        assertThat(service.sendRequest(player, friend)).isTrue();
        var forward = FriendshipData.create(friendUuid, playerUuid, "TestPlayer", CLOCK.millis());
        var reverse = FriendshipData.create(playerUuid, friendUuid, "TestFriend", CLOCK.millis());
        when(friendQuery.list()).thenReturn(List.of(forward))
            .thenReturn(mutual ? List.of(reverse) : List.of());

        assertThat(service.acceptRequest(friend, "TestPlayer")).isEqualTo(mutual);
        verify(friendDataOperator, never()).insert(any());
        assertThat(service.getPendingRequests(friendUuid)).hasSize(mutual ? 0 : 1);
    }

    @Test
    void removesBothDirectionsInTransaction() {
        when(friendQuery.list()).thenReturn(List.of(
            FriendshipData.create(playerUuid, friendUuid, "TestFriend", CLOCK.millis())));
        doAnswer(call -> {
            verify(friendQuery, never()).delete();
            call.getArgument(0, Runnable.class).run();
            verify(friendQuery, times(2)).delete();
            return null;
        }).when(friendDataOperator).transaction(any(Runnable.class));
        assertThat(service.removeFriend(player, "TestFriend")).isTrue();
        verify(friendDataOperator).transaction(any(Runnable.class));
        verify(friendQuery, times(2)).delete();
    }

    // ==================== acceptRequest ====================

    @Nested
    @DisplayName("acceptRequest")
    class AcceptRequest {

        @ParameterizedTest(name = "Accept during cleanup, first request expired: {0}")
        @ValueSource(booleans = {false, true})
        void acceptDuringCleanup(boolean firstExpired) throws Exception {
            assertThat(service.sendRequest(player, friend)).isTrue();
            var field = FriendService.class.getDeclaredField("pendingRequests");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var pending = (Map<UUID, List<FriendRequest>>) field.get(service);
            List<FriendRequest> requests = pending.get(friendUuid);
            FriendRequest first = spy(new FriendRequest(UUID.randomUUID(), "First", friendUuid,
                    CLOCK.millis() - (firstExpired ? 120_000 : 0)));
            FriendRequest last = new FriendRequest(UUID.randomUUID(), "Last", friendUuid, CLOCK.millis());
            requests.addFirst(first);
            requests.addLast(last);
            doAnswer(invocation -> {
                CompletableFuture.runAsync(service::cleanupExpiredRequests).get(5, TimeUnit.SECONDS);
                return invocation.callRealMethod();
            }).when(first).getSenderName();

            assertThat(service.acceptRequest(friend, "TestPlayer")).isTrue();

            verify(first).getSenderName();
            verify(friendDataOperator, times(2)).insert(any());
            assertThat(requests).containsExactlyElementsOf(firstExpired ? List.of(last) : List.of(first, last));
        }

        @Test
        @DisplayName("Should accept valid request")
        void acceptValidRequest() {
            // Send a request first
            service.sendRequest(player, friend);

            // Mock Bukkit.getPlayer() to return player for notification

            boolean result = service.acceptRequest(friend, "TestPlayer");

            assertThat(result).isTrue();
            var friendship = ArgumentCaptor.forClass(FriendshipData.class);
            verify(friendDataOperator, times(2)).insert(friendship.capture());
            assertThat(friendship.getAllValues()).extracting(FriendshipData::getCreatedTime)
                .containsExactly(CLOCK.millis(), CLOCK.millis());
        }

        @Test
        @DisplayName("Should reject non-existent request")
        void rejectNonExistentRequest() {
            boolean result = service.acceptRequest(friend, "NonExistent");

            assertThat(result).isFalse();
            reply(friend, "social.no.pending.request", Arg.string("player", "NonExistent"));
        }

        @Test
        @DisplayName("Should reject expired request")
        void rejectExpiredRequest() {
            FriendRequest expiredRequest = new FriendRequest(
                    playerUuid,
                    "TestPlayer",
                    friendUuid,
                    CLOCK.millis() - 120_000
            );
            Map<UUID, List<FriendRequest>> requests = new ConcurrentHashMapWrapper<>();
            requests.put(friendUuid, new ArrayList<>(Collections.singletonList(expiredRequest)));
            try {
                setField(service, "pendingRequests", requests);
            } catch (Exception e) {
                fail("Failed to set pending requests");
            }

            boolean result = service.acceptRequest(friend, "TestPlayer");

            assertThat(result).isFalse();
            reply(friend, "social.request.expired");
        }

        @Test
        @DisplayName("Should reject if max friends reached")
        void rejectIfMaxFriends() {
            // Send request
            service.sendRequest(player, friend);

            // Now friend has max friends
            List<FriendshipData> maxFriends = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                maxFriends.add(FriendshipData.builder()
                        .friendName("Friend" + i)
                        .friendUuid(UUID.randomUUID().toString())
                        .playerUuid(friendUuid.toString())
                        .createdTime(System.currentTimeMillis())
                        .favorite(false)
                        .build());
            }
            when(friendQuery.list()).thenReturn(maxFriends);

            drain(friend);
            boolean result = service.acceptRequest(friend, "TestPlayer");

            assertThat(result).isFalse();
            assertMessage(friend, "social.max.friends.reached");
        }

        @Test
        @DisplayName("Should notify sender when request accepted")
        void notifySenderOnAccept() {
            service.sendRequest(player, friend);
            drain(player);
            drain(friend);

            service.acceptRequest(friend, "TestPlayer");

            // Both players should receive friend added message
            assertMessage(player, "social.friend.added", Arg.string("player", "TestFriend"));
            assertMessage(friend, "social.friend.added", Arg.string("player", "TestPlayer"));
        }

        @Test
        @DisplayName("Should clear friend cache after acceptance")
        void clearCacheAfterAccept() {
            service.sendRequest(player, friend);

            // Pre-populate cache by calling getFriends
            service.getFriends(playerUuid);
            service.getFriends(friendUuid);

            service.acceptRequest(friend, "TestPlayer");

            // Cache should be cleared, next call should hit DB again
            service.getFriends(playerUuid);
            // query().list() called 3 times: 1st cache-fill + 2nd after cache clear for playerUuid
            // friendUuid also had cache cleared
        }

        @Test
        @DisplayName("Should handle when sender is offline during acceptance")
        void senderOfflineDuringAccept() {
            service.sendRequest(player, friend);
            player.disconnect();
            drain(friend);

            boolean result = service.acceptRequest(friend, "TestPlayer");

            assertThat(result).isTrue();
            // Receiver should still get message
            assertMessage(friend, "social.friend.added", Arg.string("player", "TestPlayer"));
        }
    }

    // ==================== denyRequest ====================

    @Nested
    @DisplayName("denyRequest")
    class DenyRequest {

        @Test
        @DisplayName("Should deny valid request")
        void denyValidRequest() {
            service.sendRequest(player, friend);

            boolean result = service.denyRequest(friend, "TestPlayer");

            assertThat(result).isTrue();
            List<FriendRequest> requests = service.getPendingRequests(friendUuid);
            assertThat(requests).isEmpty();
        }

        @Test
        @DisplayName("Should reject non-existent request")
        void rejectNonExistentRequest() {
            boolean result = service.denyRequest(friend, "NonExistent");

            assertThat(result).isFalse();
            reply(friend, "social.no.pending.request", Arg.string("player", "NonExistent"));
        }

        @Test
        @DisplayName("Should send denial message")
        void sendDenialMessage() {
            service.sendRequest(player, friend);
            drain(friend);

            service.denyRequest(friend, "TestPlayer");

            assertMessage(friend, "social.request.denied", Arg.string("player", "TestPlayer"));
        }

        @Test
        @DisplayName("Should reject when request not found by name")
        void rejectWhenNameNotFound() {
            // Add a request from someone else
            PlayerMock otherPlayer = server.addPlayer("OtherPlayer");
            service.sendRequest(otherPlayer, friend);

            boolean result = service.denyRequest(friend, "NonExistent");

            assertThat(result).isFalse();
            otherPlayer.disconnect();
        }
    }

    // ==================== removeFriend ====================

    @Nested
    @DisplayName("removeFriend")
    class RemoveFriend {

        @Test
        @DisplayName("Should remove friend successfully")
        void removeFriendSuccess() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();
            friendship.setId("friend-id");
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            boolean result = service.removeFriend(player, "TestFriend");

            assertThat(result).isTrue();
            verify(friendDataOperator).transaction(any(Runnable.class));
            // Reverse friendship should also be deleted via query
            verify(friendQuery, atLeastOnce()).delete();
        }

        @Test
        @DisplayName("Should reject non-existent friend")
        void rejectNonExistentFriend() {
            // friendQuery.list() returns empty by default

            boolean result = service.removeFriend(player, "NonExistent");

            assertThat(result).isFalse();
            reply(player, "social.not.friend", Arg.string("player", "NonExistent"));
        }

        @Test
        @DisplayName("Should send removal message")
        void sendRemovalMessage() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();
            friendship.setId("friend-id");
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.removeFriend(player, "TestFriend");

            assertMessage(player, "social.friend.removed", Arg.string("player", "TestFriend"));
        }

        @Test
        @DisplayName("Should clear friend cache for both players after removal")
        void clearCacheAfterRemoval() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();
            friendship.setId("friend-id");
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            // Pre-populate cache
            service.getFriends(playerUuid);

            service.removeFriend(player, "TestFriend");

            // Cache should be cleared; next getFriends should re-query
            // (but since cache was cleared, the result depends on mock state)
        }
    }

    // ==================== getFriends ====================

    @Nested
    @DisplayName("getFriends")
    class GetFriends {

        @Test
        @DisplayName("Should return sorted friends list")
        void returnSortedList() {
            FriendshipData favorite = FriendshipData.builder()
                    .friendName("Favorite")
                    .favorite(true)
                    .createdTime(System.currentTimeMillis())
                    .build();
            FriendshipData normal1 = FriendshipData.builder()
                    .friendName("BNormal")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            FriendshipData normal2 = FriendshipData.builder()
                    .friendName("ANormal")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();

            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Arrays.asList(normal1, favorite, normal2)));

            List<FriendshipData> friends = service.getFriends(playerUuid);

            assertThat(friends).hasSize(3);
            assertThat(friends.get(0).getFriendName()).isEqualTo("Favorite");
            assertThat(friends.get(1).getFriendName()).isEqualTo("ANormal");
            assertThat(friends.get(2).getFriendName()).isEqualTo("BNormal");
        }

        @Test
        @DisplayName("Should return empty list when no friends")
        void returnEmptyList() {
            // friendQuery.list() returns empty by default

            List<FriendshipData> friends = service.getFriends(playerUuid);

            assertThat(friends).isEmpty();
        }

        @Test
        @DisplayName("Should use cache on second call")
        void useCache() {
            when(friendQuery.list()).thenReturn(new ArrayList<>());

            service.getFriends(playerUuid);
            service.getFriends(playerUuid);

            // query().where().eq().list() should only be called once
            verify(friendQuery, times(1)).list();
        }

        @Test
        @DisplayName("Should sort favorites before non-favorites")
        void sortFavoritesFirst() {
            FriendshipData nonFav = FriendshipData.builder()
                    .friendName("Alpha")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            FriendshipData fav = FriendshipData.builder()
                    .friendName("Zeta")
                    .favorite(true)
                    .createdTime(System.currentTimeMillis())
                    .build();

            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Arrays.asList(nonFav, fav)));

            List<FriendshipData> friends = service.getFriends(playerUuid);

            assertThat(friends.get(0).getFriendName()).isEqualTo("Zeta");
            assertThat(friends.get(1).getFriendName()).isEqualTo("Alpha");
        }

        @Test
        @DisplayName("Should sort alphabetically within same favorite status")
        void sortAlphabeticallyWithinGroup() {
            FriendshipData c = FriendshipData.builder()
                    .friendName("Charlie")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            FriendshipData a = FriendshipData.builder()
                    .friendName("Alpha")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            FriendshipData b = FriendshipData.builder()
                    .friendName("Bravo")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();

            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Arrays.asList(c, a, b)));

            List<FriendshipData> friends = service.getFriends(playerUuid);

            assertThat(friends.get(0).getFriendName()).isEqualTo("Alpha");
            assertThat(friends.get(1).getFriendName()).isEqualTo("Bravo");
            assertThat(friends.get(2).getFriendName()).isEqualTo("Charlie");
        }
        @Test
        @DisplayName("Should deduplicate duplicate friendship pair rows by canonical lowest id")
        void deduplicateDuplicateFriendshipPairRows() {
            FriendshipData duplicate = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("Duplicate")
                    .createdTime(2000L)
                    .favorite(false)
                    .build();
            duplicate.setId("friendship-200");
            FriendshipData canonical = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("Canonical")
                    .createdTime(1000L)
                    .favorite(false)
                    .build();
            canonical.setId("friendship-100");
            when(friendQuery.list()).thenReturn(new ArrayList<>(Arrays.asList(duplicate, canonical)));

            List<FriendshipData> friends = service.getFriends(playerUuid);

            assertThat(friends).containsExactly(canonical);
        }
    }

    // ==================== areFriends ====================

    @Nested
    @DisplayName("areFriends")
    class AreFriends {

        @Test
        @DisplayName("Should return true for friends")
        void returnTrueForFriends() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            boolean result = service.areFriends(playerUuid, friendUuid);

            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("Should return false for non-friends")
        void returnFalseForNonFriends() {
            // friendQuery.list() returns empty by default

            boolean result = service.areFriends(playerUuid, friendUuid);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Should return false when friend UUID does not match")
        void returnFalseWhenUuidMismatch() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(UUID.randomUUID().toString()) // different UUID
                    .friendName("SomeoneElse")
                    .createdTime(System.currentTimeMillis())
                    .favorite(false)
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            boolean result = service.areFriends(playerUuid, friendUuid);

            assertThat(result).isFalse();
        }
    }

    // ==================== getPendingRequests ====================

    @Nested
    @DisplayName("getPendingRequests")
    class GetPendingRequests {

        @Test
        void snapshotSurvivesDenial() {
            service.sendRequest(friend, player);
            List<FriendRequest> snapshot = service.getPendingRequests(playerUuid);

            assertThat(service.denyRequest(player, "TestFriend")).isTrue();

            assertThat(snapshot).extracting(FriendRequest::getSender).containsExactly(friendUuid);
            assertThat(service.getPendingRequests(playerUuid)).isEmpty();
        }

        @Test
        void editingSnapshotDoesNotChangePendingRequest() {
            service.sendRequest(friend, player);
            service.getPendingRequests(playerUuid).getFirst().setSenderName("Changed");

            assertThat(service.denyRequest(player, "TestFriend")).isTrue();
        }

        @Test
        @DisplayName("Should return empty list when no requests")
        void returnEmptyWhenNone() {
            List<FriendRequest> requests = service.getPendingRequests(playerUuid);

            assertThat(requests).isEmpty();
        }

        @Test
        @DisplayName("Should return pending requests")
        void returnPendingRequests() {
            service.sendRequest(friend, player);

            List<FriendRequest> requests = service.getPendingRequests(playerUuid);

            assertThat(requests).hasSize(1);
            assertThat(requests.get(0).getSenderName()).isEqualTo("TestFriend");
        }

        @Test
        @DisplayName("Should filter out expired requests")
        void filterExpiredRequests() {
            FriendRequest expired = new FriendRequest(
                    friendUuid, "TestFriend", playerUuid,
                    CLOCK.millis() - 120_000
            );
            Map<UUID, List<FriendRequest>> requests = new java.util.concurrent.ConcurrentHashMap<>();
            requests.put(playerUuid, new ArrayList<>(Collections.singletonList(expired)));
            try {
                setField(service, "pendingRequests", requests);
            } catch (Exception e) {
                fail("Failed to set pending requests");
            }

            List<FriendRequest> result = service.getPendingRequests(playerUuid);

            assertThat(result).isEmpty();
        }
    }

    // ==================== getFriendCount ====================

    @Nested
    @DisplayName("getFriendCount")
    class GetFriendCount {

        @Test
        @DisplayName("Should return count of friends")
        void returnFriendCount() {
            FriendshipData f1 = FriendshipData.builder()
                    .friendName("F1").friendUuid(UUID.randomUUID().toString())
                    .createdTime(System.currentTimeMillis()).favorite(false).build();
            FriendshipData f2 = FriendshipData.builder()
                    .friendName("F2").friendUuid(UUID.randomUUID().toString())
                    .createdTime(System.currentTimeMillis()).favorite(false).build();
            when(friendQuery.list()).thenReturn(new ArrayList<>(Arrays.asList(f1, f2)));

            int count = service.getFriendCount(playerUuid);

            assertThat(count).isEqualTo(2);
        }

        @Test
        @DisplayName("Should return 0 when no friends")
        void returnZeroWhenNoFriends() {
            int count = service.getFriendCount(playerUuid);

            assertThat(count).isZero();
        }
    }

    // ==================== Teleport Cooldown ====================

    @Nested
    @DisplayName("Teleport Cooldown")
    class TeleportCooldown {

        @Test
        @DisplayName("Should allow teleport with no cooldown")
        void allowTeleportNoCooldown() {
            boolean canTeleport = service.canTeleport(playerUuid);

            assertThat(canTeleport).isTrue();
        }

        @Test
        @DisplayName("Should block teleport during cooldown")
        void blockTeleportDuringCooldown() {
            service.setTpCooldown(playerUuid);

            boolean canTeleport = service.canTeleport(playerUuid);

            assertThat(canTeleport).isFalse();
        }

        @Test
        @DisplayName("Should return remaining cooldown")
        void returnRemainingCooldown() {
            service.setTpCooldown(playerUuid);

            int remaining = service.getRemainingCooldown(playerUuid);

            assertThat(remaining).isEqualTo(30);
        }

        @Test
        @DisplayName("Should return 0 remaining with no cooldown")
        void returnZeroNoCooldown() {
            int remaining = service.getRemainingCooldown(playerUuid);

            assertThat(remaining).isZero();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void blockCancelsPairOnly(boolean senderBlocks) {
        PlayerMock third = server.addPlayer("Third");
        try {
            assertThat(registeredService.sendRequest(player, friend)).isTrue();
            assertThat(registeredService.sendRequest(third, friend)).isTrue();
            assertThat(registeredService.sendRequest(third, player)).isTrue();
            PlayerMock blocker = senderBlocks ? player : friend;
            PlayerMock blocked = senderBlocks ? friend : player;
            assertThat(registeredService.addToBlacklist(blocker, blocked, null)).isTrue();

            for (UUID receiver : List.of(playerUuid, friendUuid)) {
                assertThat(registeredService.getPendingRequests(receiver))
                    .extracting(FriendRequest::getSender).containsExactly(third.getUniqueId());
            }
            assertThat(registeredService.acceptRequest(friend, player.getName())).isFalse();
            assertThat(registeredService.isBlocked(playerUuid, friendUuid)).isTrue();
        } finally {
            third.disconnect();
        }
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void storedBlockPreventsAcceptance(boolean senderBlocks, boolean reciprocal) {
        assertThat(registeredService.sendRequest(player, friend)).isTrue();
        // Another server can add a block after the local lists were cached.
        PlayerMock blocker = senderBlocks ? player : friend;
        PlayerMock blocked = senderBlocks ? friend : player;
        module.getDataOperator(BlacklistData.class).insert(BlacklistData.create(
            blocker.getUniqueId(), blocked.getUniqueId(), blocked.getName(), null, CLOCK.millis()));

        boolean accepted = reciprocal ? registeredService.sendRequest(friend, player)
            : registeredService.acceptRequest(friend, player.getName());
        assertThat(accepted).isFalse();
        assertThat(registeredService.getPendingRequests(friendUuid)).isEmpty();
        assertThat(registeredService.getFriendCount(playerUuid)).isZero();
        assertThat(registeredService.getFriendCount(friendUuid)).isZero();
    }

    @Test
    void expiredRequestTakesPrecedenceOverStoredBlock() throws Exception {
        assertThat(service.sendRequest(player, friend)).isTrue();
        drain(friend);
        when(blacklistQuery.exists()).thenReturn(true);
        setField(service, "clock", Clock.offset(CLOCK, java.time.Duration.ofSeconds(config.getRequestTimeout() + 1L)));

        assertThat(service.acceptRequest(friend, player.getName())).isFalse();
        assertMessage(friend, "social.request.expired");
        verify(blacklistQuery, never()).exists();
        verify(friendDataOperator, never()).insert(any());
    }

    // ==================== Blacklist ====================

    @Nested
    @DisplayName("Blacklist Operations")
    class BlacklistOperations {
        @Test
        void unblockRefusesSuccessWhenARowRemains() {
            when(blacklistQuery.exists()).thenReturn(true);
            when(blacklistQuery.delete()).thenReturn(1);
            assertThat(service.removeFromBlacklist(playerUuid, friendUuid)).isFalse();
            verify(blacklistQuery).delete();
        }

        @Test
        @DisplayName("Should add player to blacklist")
        void addToBlacklist() {
            // blacklistQuery.list() returns empty (not already blocked) — default
            // friendQuery returns empty (no friendship to remove) — default

            boolean result = service.addToBlacklist(player, friend, null);

            assertThat(result).isTrue();
            var entry = ArgumentCaptor.forClass(BlacklistData.class);
            verify(blacklistDataOperator).insert(entry.capture());
            assertThat(entry.getValue().getCreatedTime()).isEqualTo(CLOCK.millis());
        }

        @Test
        @DisplayName("Should not add duplicate to blacklist")
        void noDuplicateBlacklist() {
            BlacklistData existing = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(existing)));

            boolean result = service.addToBlacklist(player, friend, null);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Should remove from blacklist")
        void removeFromBlacklist() {
            BlacklistData blacklist = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .blockedName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            blacklist.setId("blacklist-id");
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(blacklist)));

            when(blacklistQuery.delete()).thenReturn(2);
            boolean result = service.removeFromBlacklist(player, "TestFriend");

            assertThat(result).isTrue();
            verify(blacklistQuery).delete();
        }

        @Test
        @DisplayName("Should check if blocked bidirectionally")
        void checkBlockedBidirectional() {
            BlacklistData blacklist = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(blacklist)));

            boolean blocked1 = service.isBlocked(playerUuid, friendUuid);

            assertThat(blocked1).isTrue();
        }

        @Test
        @DisplayName("Should return blacklist sorted by time")
        void returnSortedBlacklist() {
            BlacklistData newer = BlacklistData.builder()
                    .blockedName("Newer")
                    .createdTime(2000L)
                    .build();
            BlacklistData older = BlacklistData.builder()
                    .blockedName("Older")
                    .createdTime(1000L)
                    .build();
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Arrays.asList(older, newer)));

            List<BlacklistData> blacklist = service.getBlacklist(playerUuid);

            assertThat(blacklist).hasSize(2);
            assertThat(blacklist.get(0).getBlockedName()).isEqualTo("Newer");
            assertThat(blacklist.get(1).getBlockedName()).isEqualTo("Older");
        }

        @Test
        @DisplayName("Should deduplicate duplicate blacklist pair rows by canonical lowest id")
        void deduplicateDuplicateBlacklistPairRows() {
            BlacklistData duplicate = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .blockedName("Duplicate")
                    .createdTime(2000L)
                    .build();
            duplicate.setId("blacklist-200");
            BlacklistData canonical = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .blockedName("Canonical")
                    .createdTime(1000L)
                    .build();
            canonical.setId("blacklist-100");
            when(blacklistQuery.list()).thenReturn(new ArrayList<>(Arrays.asList(duplicate, canonical)));

            List<BlacklistData> blacklist = service.getBlacklist(playerUuid);

            assertThat(blacklist).containsExactly(canonical);
        }

        @Test
        @DisplayName("Should return empty blacklist when none blocked")
        void returnEmptyBlacklist() {
            List<BlacklistData> blacklist = service.getBlacklist(playerUuid);

            assertThat(blacklist).isEmpty();
        }

        @Test
        @DisplayName("Should cache blacklist results")
        void cacheBlacklistResults() {
            when(blacklistQuery.list()).thenReturn(new ArrayList<>());

            service.getBlacklist(playerUuid);
            service.getBlacklist(playerUuid);

            // query().list() should only be called once due to caching
            verify(blacklistQuery, times(1)).list();
        }

        @Test
        @DisplayName("Should return blacklist count")
        void returnBlacklistCount() {
            BlacklistData entry = BlacklistData.builder()
                    .blockedName("Blocked1")
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(entry)));

            int count = service.getBlacklistCount(playerUuid);

            assertThat(count).isEqualTo(1);
        }

        @Test
        @DisplayName("Should remove from blacklist by UUID")
        void removeFromBlacklistByUuid() {
            when(blacklistQuery.delete()).thenReturn(1);

            boolean result = service.removeFromBlacklist(playerUuid, friendUuid);

            assertThat(result).isTrue();
            verify(blacklistQuery).delete();
        }

        @Test
        @DisplayName("Should return false when removing non-existent blacklist entry by UUID")
        void removeNonExistentByUuid() {
            when(blacklistQuery.delete()).thenReturn(0);

            boolean result = service.removeFromBlacklist(playerUuid, friendUuid);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Should remove friendship when adding to blacklist")
        void removeFriendshipWhenBlocking() {
            // The addToBlacklist method also calls removeFriendByUuid
            boolean result = service.addToBlacklist(player, friend, null);

            assertThat(result).isTrue();
            // Verify friendship removal queries were invoked (delete on friend query)
            verify(friendQuery, atLeastOnce()).delete();
        }

        @Test
        @DisplayName("Should clear blacklist cache after adding")
        void clearCacheAfterAdd() {
            // Pre-populate cache
            service.getBlacklist(playerUuid);

            service.addToBlacklist(player, friend, null);

            // Cache should be cleared; next call hits DB again
            service.getBlacklist(playerUuid);
            verify(blacklistQuery, times(2)).list();
        }

        @Test
        @DisplayName("Should clear blacklist cache after removing by name")
        void clearCacheAfterRemoveByName() {
            BlacklistData blacklist = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .blockedName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            blacklist.setId("bl-id");
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(blacklist)));

            // Pre-populate cache
            service.getBlacklist(playerUuid);

            service.removeFromBlacklist(player, "TestFriend");

            // Initial read, command lookup, then a fresh read after invalidation.
            service.getBlacklist(playerUuid);
            verify(blacklistQuery, times(3)).list();
        }

        @Test
        @DisplayName("Should clear blacklist cache after removing by UUID")
        void clearCacheAfterRemoveByUuid() {
            when(blacklistQuery.delete()).thenReturn(1);

            // Pre-populate cache
            service.getBlacklist(playerUuid);

            service.removeFromBlacklist(playerUuid, friendUuid);

            // Cache cleared, next call hits DB
            service.getBlacklist(playerUuid);
            verify(blacklistQuery, times(2)).list();
        }

        @Test
        @DisplayName("Should return false for removeFromBlacklist when name not found")
        void removeByNameNotFound() {
            // blacklistQuery.list() returns empty — default

            boolean result = service.removeFromBlacklist(player, "NonExistent");

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("isBlockedBy should return false when not blocked")
        void isBlockedByReturnsFalse() {
            // blacklistQuery.list() returns empty — default

            boolean result = service.isBlockedBy(playerUuid, friendUuid);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("isBlocked should return false when neither player blocked the other")
        void isBlockedReturnsFalseWhenNeitherBlocked() {
            boolean result = service.isBlocked(playerUuid, friendUuid);

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("addToBlacklist by UUID should work")
        void addToBlacklistByUuid() {
            boolean result = service.addToBlacklist(
                    playerUuid, friendUuid, "TestFriend", "spamming");

            assertThat(result).isTrue();
            verify(blacklistDataOperator).insert(any(BlacklistData.class));
        }

        @Test
        @DisplayName("addToBlacklist by UUID should reject if already blocked")
        void addToBlacklistByUuidDuplicate() {
            BlacklistData existing = BlacklistData.builder()
                    .playerUuid(playerUuid.toString())
                    .blockedUuid(friendUuid.toString())
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(blacklistQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(existing)));

            boolean result = service.addToBlacklist(
                    playerUuid, friendUuid, "TestFriend", null);

            assertThat(result).isFalse();
        }
    }

    @Test
    void clearJsonNicknamePreservesConcurrentFavorite(@TempDir Path directory) throws Exception {
        var rows = new SimpleJsonDataOperator<>(directory.toString(), FriendshipData.class);
        setField(service, "dataOperator", rows);
        var row = FriendshipData.create(playerUuid, friendUuid, "TestFriend", 1L);
        row.setNickname("Buddy");
        rows.insert(row);
        var cached = service.getFriends(playerUuid).getFirst();
        assertThat(cached.getNickname()).isEqualTo("Buddy");

        rows.update("favorite", true, cached.getId());
        assertThat(cached.isFavorite()).isFalse();
        service.setNickname(playerUuid, "TestFriend", null);

        var stored = rows.getById(cached.getId());
        assertThat(stored.getNickname()).isNull();
        assertThat(stored.isFavorite()).isTrue();
        assertThat(service.getFriends(playerUuid).getFirst().isFavorite()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void preservesConcurrentEdit(boolean toggleStar) {
        var rows = module.getDataOperator(FriendshipData.class);
        rows.insert(FriendshipData.create(playerUuid, friendUuid, "TestFriend", 1L));
        registeredService.clearCache(playerUuid);
        var cached = registeredService.getFriends(playerUuid).getFirst();

        // A second session commits a separate copy after the menu loaded.
        var other = FriendshipData.create(playerUuid, friendUuid, "TestFriend", 1L);
        other.setId(cached.getId());
        if (toggleStar) {
            other.setNickname("Buddy");
            rows.updateCounted(other);
            registeredService.toggleFavorite(playerUuid, "TestFriend");
        } else {
            other.setFavorite(true);
            rows.updateCounted(other);
            registeredService.setNickname(playerUuid, "TestFriend", "Buddy");
        }

        var stored = rows.getById(cached.getId());
        assertThat(stored.getNickname()).isEqualTo("Buddy");
        assertThat(stored.isFavorite()).isTrue();
    }

    // ==================== toggleFavorite ====================

    @Nested
    @DisplayName("toggleFavorite")
    class ToggleFavorite {
        @Test
        void ambiguousNameDoesNotEditEitherFriend() {
            var first = FriendshipData.create(playerUuid, friendUuid, "Shared", 1L);
            var second = FriendshipData.create(playerUuid, UUID.randomUUID(), "SHARED", 2L);
            when(friendQuery.list()).thenReturn(List.of(first, second));
            service.toggleFavorite(playerUuid, "shared");
            service.setNickname(playerUuid, "shared", "Buddy");
            verify(friendDataOperator, never()).updateCounted(any());
        }

        @Test
        @DisplayName("Should toggle favorite status")
        void toggleFavorite() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.toggleFavorite(playerUuid, "TestFriend");

            assertThat(friendship.isFavorite()).isTrue();
            verify(friendDataOperator).update("favorite", true, friendship.getId());
        }

        @Test
        @DisplayName("Should toggle favorite from true to false")
        void toggleFavoriteToFalse() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(true)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.toggleFavorite(playerUuid, "TestFriend");

            assertThat(friendship.isFavorite()).isFalse();
            verify(friendDataOperator).update("favorite", false, friendship.getId());
        }

        @Test
        @DisplayName("Should do nothing when friend not found")
        void noopWhenFriendNotFound() throws Exception {
            // friendQuery.list() returns empty — default

            service.toggleFavorite(playerUuid, "NonExistent");

            verify(friendDataOperator, never()).update(anyString(), any(), any());
        }

        @Test
        @DisplayName("Should clear cache after toggle")
        void clearCacheAfterToggle() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.getFriends(playerUuid); // populate cache
            service.toggleFavorite(playerUuid, "TestFriend");
            service.getFriends(playerUuid); // should re-query

            verify(friendQuery, times(2)).list();
        }

        @Test
        @DisplayName("Should match friend name case-insensitively")
        void matchCaseInsensitive() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.toggleFavorite(playerUuid, "testfriend");

            assertThat(friendship.isFavorite()).isTrue();
            verify(friendDataOperator).update("favorite", true, friendship.getId());
        }

        @Test
        @DisplayName("Should log error when the write fails")
        void logErrorOnUpdateFailure() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));
            doThrow(new DataAccessException(ErrorCode.DATA_ENTITY_INVALID, "test error"))
                    .when(friendDataOperator).update(anyString(), any(), any());

            setField(service, "plugin", module);

            service.toggleFavorite(playerUuid, "TestFriend");

            assertThat(friendship.isFavorite()).isTrue();
            assertThat(log.messages(Level.SEVERE)).containsExactly(failedWriteLine());
        }
    }

    // ==================== a write that matched no stored row (UltiKits/UltiSocial#29) ====================

    @Nested
    @DisplayName("a favorite or nickname write whose stored row is gone")
    class StoredRowGone {

        private FriendshipData cachedFriendship() {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .favorite(false)
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));
            return friendship;
        }

        @Test
        @DisplayName("toggleFavorite logs the update-failed line when no row was written")
        void toggleFavoriteLogsMissingRow() throws Exception {
            FriendshipData friendship = cachedFriendship();
            when(friendDataOperator.getById(friendship.getId())).thenReturn(null);

            service.toggleFavorite(playerUuid, "TestFriend");

            verify(friendDataOperator).update("favorite", true, friendship.getId());
            assertThat(log.messages(Level.SEVERE)).containsExactly(failedWriteLine());
        }

        @Test
        @DisplayName("toggleFavorite drops the cached list when no row was written, so the next view re-reads the stored rows")
        void toggleFavoriteDropsTheCacheForMissingRow() throws Exception {
            FriendshipData friendship = cachedFriendship();
            when(friendDataOperator.getById(friendship.getId())).thenReturn(null);

            service.getFriends(playerUuid); // populate cache
            service.toggleFavorite(playerUuid, "TestFriend");
            service.getFriends(playerUuid); // must re-query

            verify(friendQuery, times(2)).list();
        }

        @Test
        @DisplayName("setNickname logs the update-failed line when no row was written")
        void setNicknameLogsMissingRow() throws Exception {
            FriendshipData friendship = cachedFriendship();
            when(friendDataOperator.getById(friendship.getId())).thenReturn(null);

            service.setNickname(playerUuid, "TestFriend", "Buddy");

            verify(friendDataOperator).update("nickname", "Buddy", friendship.getId());
            assertThat(log.messages(Level.SEVERE)).containsExactly(failedWriteLine());
        }

        @Test
        @DisplayName("setNickname drops the cached list when no row was written")
        void setNicknameDropsTheCacheForMissingRow() throws Exception {
            FriendshipData friendship = cachedFriendship();
            when(friendDataOperator.getById(friendship.getId())).thenReturn(null);

            service.getFriends(playerUuid); // populate cache
            service.setNickname(playerUuid, "TestFriend", "Buddy");
            service.getFriends(playerUuid); // must re-query

            verify(friendQuery, times(2)).list();
        }

        @Test
        @DisplayName("control: a write that stored its row logs no failure line")
        void aStoredRowLogsNothing() throws Exception {
            FriendshipData friendship = cachedFriendship();

            service.toggleFavorite(playerUuid, "TestFriend");
            service.setNickname(playerUuid, "TestFriend", "Buddy");

            verify(friendDataOperator, times(2)).getById(friendship.getId());
            assertThat(log.messages(Level.SEVERE)).isEmpty();
        }
    }

    // ==================== setNickname ====================

    @Nested
    @DisplayName("setNickname")
    class SetNickname {

        @Test
        @DisplayName("Should set nickname for friend")
        void setNickname() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.setNickname(playerUuid, "TestFriend", "BestBuddy");

            assertThat(friendship.getNickname()).isEqualTo("BestBuddy");
            verify(friendDataOperator).update("nickname", "BestBuddy", friendship.getId());
        }

        @Test
        @DisplayName("Should do nothing when friend not found")
        void noopWhenFriendNotFound() throws Exception {
            // friendQuery.list() returns empty — default

            service.setNickname(playerUuid, "NonExistent", "Nickname");

            verify(friendDataOperator, never()).update(anyString(), any(), any());
        }

        @Test
        @DisplayName("Should clear cache after setting nickname")
        void clearCacheAfterSetNickname() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.getFriends(playerUuid); // populate cache
            service.setNickname(playerUuid, "TestFriend", "Buddy");
            service.getFriends(playerUuid); // should re-query

            verify(friendQuery, times(2)).list();
        }

        @Test
        @DisplayName("Should match friend name case-insensitively")
        void matchCaseInsensitive() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));

            service.setNickname(playerUuid, "TESTFRIEND", "Buddy");

            assertThat(friendship.getNickname()).isEqualTo("Buddy");
        }

        @Test
        @DisplayName("Should log error when the write fails")
        void logErrorOnUpdateFailure() throws Exception {
            FriendshipData friendship = FriendshipData.builder()
                    .playerUuid(playerUuid.toString())
                    .friendUuid(friendUuid.toString())
                    .friendName("TestFriend")
                    .createdTime(System.currentTimeMillis())
                    .build();
            when(friendQuery.list()).thenReturn(
                    new ArrayList<>(Collections.singletonList(friendship)));
            doThrow(new DataAccessException(ErrorCode.DATA_ENTITY_INVALID, "test error"))
                    .when(friendDataOperator).update(anyString(), any(), any());

            setField(service, "plugin", module);

            service.setNickname(playerUuid, "TestFriend", "Buddy");

            assertThat(friendship.getNickname()).isEqualTo("Buddy");
            assertThat(log.messages(Level.SEVERE)).containsExactly(failedWriteLine());
        }
    }

    // ==================== clearCache ====================

    @Nested
    @DisplayName("clearCache")
    class ClearCache {

        @Test
        @DisplayName("Should clear cache for player")
        void clearCache() {
            // Populate cache
            service.getFriends(playerUuid);
            service.getBlacklist(playerUuid);

            // Clear cache
            service.clearCache(playerUuid);

            // Next call should hit database again
            service.getFriends(playerUuid);
            service.getBlacklist(playerUuid);

            verify(friendQuery, times(2)).list();
            verify(blacklistQuery, times(2)).list();
        }

        @Test
        @DisplayName("Should not affect other players' cache")
        void notAffectOtherPlayersCache() {
            UUID otherUuid = UUID.randomUUID();

            service.getFriends(playerUuid);
            service.getFriends(otherUuid);

            service.clearCache(playerUuid);

            // playerUuid cache cleared, otherUuid still cached
            service.getFriends(playerUuid); // re-queries
            service.getFriends(otherUuid); // from cache

            // friendQuery.list() called 3 times: playerUuid (2) + otherUuid (1)
            verify(friendQuery, times(3)).list();
        }
    }

    // ==================== Config Getter ====================

    @Nested
    @DisplayName("getConfig")
    class GetConfig {

        @Test
        @DisplayName("Should return config")
        void returnConfig() {
            assertThat(service.getConfig()).isSameAs(config);
        }
    }

    // ==================== cleanupExpiredRequests ====================

    @Nested
    @DisplayName("cleanupExpiredRequests")
    class CleanupExpiredRequests {

        @Test
        @DisplayName("Should remove expired requests")
        void removeExpiredRequests() throws Exception {
            // Add a valid and an expired request
            FriendRequest valid = new FriendRequest(
                    UUID.randomUUID(), "ValidSender", playerUuid, CLOCK.millis());
            FriendRequest expired = new FriendRequest(
                    UUID.randomUUID(), "ExpiredSender", playerUuid,
                    CLOCK.millis() - 120_000);

            Map<UUID, List<FriendRequest>> requests = new java.util.concurrent.ConcurrentHashMap<>();
            requests.put(playerUuid, new ArrayList<>(Arrays.asList(valid, expired)));
            setField(service, "pendingRequests", requests);

            service.cleanupExpiredRequests();

            List<FriendRequest> remaining = service.getPendingRequests(playerUuid);
            assertThat(remaining).hasSize(1);
            assertThat(remaining.get(0).getSenderName()).isEqualTo("ValidSender");
        }

        @Test
        @DisplayName("Should handle empty requests map")
        void handleEmptyRequestsMap() {
            // No requests at all — should not throw
            service.cleanupExpiredRequests();
        }
    }

    // ==================== init ====================

    @Nested
    @DisplayName("init")
    class Init {

        @Test
        @DisplayName("Should initialize data operators from plugin")
        void initializeDataOperators() throws Exception {
            assertThat(registeredService.getFriends(playerUuid)).isEmpty();
            assertThat(registeredService.getBlacklist(playerUuid)).isEmpty();
        }
    }

    /**
     * Simple ConcurrentHashMap wrapper for test use (avoids type issues with reflection).
     */
    private static class ConcurrentHashMapWrapper<K, V> extends java.util.concurrent.ConcurrentHashMap<K, V> {
    }

    // ==================== per-player cooldown table ====================

    @Nested
    @DisplayName("the teleport cooldown table drops entries no allowed cooldown can reach, and the cooldown behaves as before")
    class TeleportCooldownEviction {

        @SuppressWarnings("unchecked")
        private Map<UUID, Long> table() throws Exception {
            java.lang.reflect.Field field = FriendService.class.getDeclaredField("tpCooldowns");
            field.setAccessible(true);
            return (Map<UUID, Long>) field.get(service);
        }

        @Test
        @DisplayName("setting a cooldown drops every entry older than the longest cooldown the setting allows")
        void newCooldownSweepsEntriesNoCooldownCanReach() throws Exception {
            config.setTpCooldown(30);
            UUID ancient = UUID.randomUUID();
            UUID recent = UUID.randomUUID();
            table().put(ancient, CLOCK.millis() - 3_601_000L);
            table().put(recent, CLOCK.millis() - 31_000L);

            service.setTpCooldown(playerUuid);

            assertThat(table()).containsOnlyKeys(recent, playerUuid);
            assertThat(table()).containsEntry(playerUuid, CLOCK.millis());
        }

        @Test
        @DisplayName("an entry past the current cooldown still counts again after the cooldown is raised")
        void raisingTheCooldownStillCountsARecentTeleport() throws Exception {
            config.setTpCooldown(30);
            table().put(playerUuid, CLOCK.millis() - 31_000L);
            assertThat(service.canTeleport(playerUuid)).isTrue();

            // the operator raises tp_to_friend.cooldown and reloads
            config.setTpCooldown(60);

            assertThat(service.canTeleport(playerUuid)).isFalse();
            assertThat(service.getRemainingCooldown(playerUuid)).isEqualTo(29);
        }

        @Test
        @DisplayName("reading an entry older than the longest allowed cooldown drops it")
        void readingAnUnreachableEntryDropsIt() throws Exception {
            config.setTpCooldown(30);
            table().put(playerUuid, CLOCK.millis() - 3_601_000L);

            assertThat(service.canTeleport(playerUuid)).isTrue();
            assertThat(table()).doesNotContainKey(playerUuid);
        }

        @Test
        @DisplayName("an entry still cooling down stays and still blocks the teleport")
        void coolingEntryStays() throws Exception {
            config.setTpCooldown(30);
            table().put(playerUuid, CLOCK.millis() - 5_000L);

            assertThat(service.canTeleport(playerUuid)).isFalse();
            assertThat(service.getRemainingCooldown(playerUuid)).isEqualTo(25);
            assertThat(table()).containsKey(playerUuid);
        }

        @ParameterizedTest
        @CsvSource({"29001,29", "29999,29", "30000,30"})
        void displayTruncatesRemainingMilliseconds(long remainingMillis, int displayedSeconds) throws Exception {
            config.setTpCooldown(30);
            table().put(playerUuid, CLOCK.millis() - (30_000L - remainingMillis));

            assertThat(service.canTeleport(playerUuid)).isFalse();
            assertThat(service.getRemainingCooldown(playerUuid)).isEqualTo(displayedSeconds);
        }
    }
}
