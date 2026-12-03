package com.ultikits.plugins.social.listener;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import net.kyori.adventure.text.Component;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiSocial.class, config = @ConfigOverride(module = UltiSocial.class,
    entity = SocialConfig.class, key = "notifications.friend_world_change.enabled", value = "true"))
class FriendWorldNotificationTest {
    @Autowired private UltiSocial module;
    @Autowired private SocialListener listener;
    @Autowired private FriendService service;
    @Autowired private SocialConfig config;
    @Autowired private Messages messages;
    private final AtomicLong now = new AtomicLong(-100);
    private ServerMock server;
    private PlayerMock arrival;
    private PlayerMock friend;
    private WorldMock destination;
    private WorldMock origin;
    private Plugin framework;

    @BeforeEach
    void prepare(ServerMock server) throws Exception {
        this.server = server;
        framework = server.getPluginManager().getPlugin("UltiTools");
        config.setNotifyFriendWorldChange(true);
        config.setFriendWorldChangeCooldown(30);
        config.setNotifyFriendOnline(true);
        config.setNotifyFriendOffline(true);
        setListenerField(listener, "nanoTime", (LongSupplier) now::get);
        origin = server.addSimpleWorld("origin-" + UUID.randomUUID());
        destination = server.addSimpleWorld("survival-" + UUID.randomUUID());
        arrival = player("Arriving", destination);
        friend = player("Friend", destination);
        link(arrival, friend);
    }

    @AfterEach
    void disconnectPlayers() {
        for (var online : java.util.List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    private PlayerMock player(String name, WorldMock world) {
        PlayerMock player = server.addPlayer(name);
        player.setLocale(Locale.US);
        player.teleport(world.getSpawnLocation());
        drain(player);
        return player;
    }

    private void link(PlayerMock first, PlayerMock second) {
        assertThat(service.sendRequest(first, second)).isTrue();
        assertThat(service.acceptRequest(second, first.getName())).isTrue();
        drain(first);
        drain(second);
    }

    private void changeWorld() {
        server.getPluginManager().callEvent(new PlayerChangedWorldEvent(arrival, origin));
    }

    @Test
    void defaultDisabledAndThirtySecondCooldown() {
        SocialConfig defaults = new SocialConfig("unused.yml");
        assertThat(defaults.isNotifyFriendWorldChange()).isFalse();
        assertThat(defaults.getFriendWorldChangeCooldown()).isEqualTo(30);
        config.setNotifyFriendWorldChange(false);
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
    }

    @Test
    void registeredHandlerNotifiesOnlyFriendsInDestinationNeverSelfOrOtherWorld() {
        PlayerMock stranger = player("Stranger", destination);
        PlayerMock distant = player("Distant", origin);
        PlayerMock second = player("Second", destination);
        link(arrival, distant);
        link(arrival, second);
        changeWorld();
        assertArrival(friend, arrival);
        assertArrival(second, arrival);
        assertThat(stranger.nextComponentMessage()).isNull();
        assertThat(distant.nextComponentMessage()).isNull();
        assertThat(arrival.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void respectsEitherDirectionBlockAndVisibility(boolean arrivingBlocks) {
        var blockedRows = module.getDataOperator(BlacklistData.class);
        var blocker = arrivingBlocks ? arrival : friend;
        var blocked = arrivingBlocks ? friend : arrival;
        blockedRows.insert(BlacklistData.create(
            blocker.getUniqueId(), blocked.getUniqueId(), blocked.getName()));
        service.clearCache(blocker.getUniqueId());
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        assertThat(service.removeFromBlacklist(blocker, blocked.getName())).isTrue();
        friend.hidePlayer(framework, arrival);
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        friend.showPlayer(framework, arrival);
        changeWorld();
        assertArrival(friend, arrival);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void respectsExplicitDenialAndGrantForBothSides(boolean arrivingPermission) {
        var player = arrivingPermission ? arrival : friend;
        var attachment = player.addAttachment(framework, "ultisocial.notify.world", false);
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        attachment.setPermission("ultisocial.notify.world", true);
        changeWorld();
        assertArrival(friend, arrival);
    }

    @Test
    void monotonicCooldownSpansWorldsAndSuppressedEventsDoNotExtendIt() {
        changeWorld();
        assertArrival(friend, arrival);
        now.addAndGet(TimeUnit.SECONDS.toNanos(30) - 1);
        arrival.teleport(origin.getSpawnLocation());
        friend.teleport(origin.getSpawnLocation());
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        now.incrementAndGet();
        changeWorld();
        assertArrival(friend, arrival);
    }

    @Test
    void emptyAudienceDoesNotConsumeCooldown() {
        friend.hidePlayer(framework, arrival);
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        friend.showPlayer(framework, arrival);
        changeWorld();
        assertArrival(friend, arrival);
    }

    @Test
    void zeroCooldownAndLiveToggleApplyImmediately() {
        changeWorld();
        assertArrival(friend, arrival);
        config.setNotifyFriendWorldChange(false);
        now.addAndGet(TimeUnit.SECONDS.toNanos(30));
        changeWorld();
        assertThat(friend.nextComponentMessage()).isNull();
        config.setNotifyFriendWorldChange(true);
        config.setFriendWorldChangeCooldown(0);
        changeWorld();
        assertArrival(friend, arrival);
        changeWorld();
        assertArrival(friend, arrival);
    }

    @Test
    void quitClearsThrottleEvenWhenOfflineNoticesDisabled() {
        config.setNotifyFriendOffline(false);
        changeWorld();
        assertArrival(friend, arrival);
        server.getPluginManager().callEvent(new PlayerQuitEvent(arrival, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        assertThat(friend.nextComponentMessage()).isNull();
        changeWorld();
        assertArrival(friend, arrival);
    }

    @Test
    void eachArrivingPlayerHasIndependentCooldown() {
        PlayerMock second = player("Second", destination);
        link(second, friend);
        changeWorld();
        assertArrival(friend, arrival);
        server.getPluginManager().callEvent(new PlayerChangedWorldEvent(second, origin));
        assertArrival(friend, second);
    }

    @Test
    void loginDoesNotSendWorldArrivalNotification() {
        config.setNotifyFriendOnline(false);
        server.getPluginManager().callEvent(new PlayerJoinEvent(arrival, Component.empty()));
        assertThat(friend.nextComponentMessage()).isNull();
    }

    @Test
    void fallsBackToChatAndDoesNotExpandLegacyCodesOrPlaceholdersInWorldName() throws Exception {
        SocialListener fallback = new SocialListener();
        setListenerField(fallback, "friendService", service);
        setListenerField(fallback, "messages", messages);
        friend.setLocale(Locale.SIMPLIFIED_CHINESE);
        var literal = server.addSimpleWorld("&a{PLAYER}");
        arrival.teleport(literal.getSpawnLocation());
        friend.teleport(literal.getSpawnLocation());
        drain(friend);
        fallback.onPlayerChangedWorld(new PlayerChangedWorldEvent(arrival, destination));
        assertArrival(friend, arrival);
    }

    private void assertArrival(PlayerMock recipient, PlayerMock who) {
        new MessageAssertions(messages).assertMessage(recipient, messages.key("social.friend.world.changed"),
            string("player", who.getName()), string("world", who.getWorld().getName()));
        assertThat(recipient.nextComponentMessage()).isNull();
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    private static void setListenerField(SocialListener listener, String name, Object value) throws Exception {
        var field = SocialListener.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(listener, value);
    }
}
