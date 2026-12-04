package com.ultikits.plugins.social.listener;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class SocialListenerTest {
    @Autowired private UltiSocial module;
    @Autowired private FriendService friends;
    @Autowired private SocialConfig config;
    @Autowired private Messages messages;
    private ServerMock server;
    private PlayerMock arrival;
    private PlayerMock english;
    private PlayerMock chinese;
    private PlayerMock stranger;

    @BeforeEach
    void prepare(ServerMock server) {
        this.server = server;
        config.setNotifyFriendOnline(true);
        config.setNotifyFriendOffline(true);
        var defaults = new SocialConfig("unused.yml");
        config.setFriendOnlineMessage(defaults.getFriendOnlineMessage());
        config.setFriendOfflineMessage(defaults.getFriendOfflineMessage());
        arrival = server.addPlayer("Arriving");
        english = server.addPlayer("English");
        chinese = server.addPlayer("Chinese");
        stranger = server.addPlayer("Stranger");
        english.setLocale(Locale.US);
        chinese.setLocale(Locale.SIMPLIFIED_CHINESE);
        link(english);
        link(chinese);
        for (var player : List.of(arrival, english, chinese, stranger)) {
            while (player.nextComponentMessage() != null) {
                continue;
            }
        }
    }

    @AfterEach
    void disconnect() {
        for (var online : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void eachFriendAndOnlyFriendsReceiveTheNoticeInTheirOwnLanguage(boolean join) {
        fire(null, join, false);
        var assertion = new MessageAssertions(messages);
        var key = messages.key(join ? "social.friend.online" : "social.friend.offline");
        assertion.assertMessage(english, key, string("player", "Arriving"));
        assertion.assertMessage(chinese, key, string("player", "Arriving"));
        assertNoNotices();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void disabledSettingStopsTheNotice(boolean join) {
        if (join) config.setNotifyFriendOnline(false);
        else config.setNotifyFriendOffline(false);
        fire(null, join, false);
        assertNoNotices();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void legacyCustomTextIsLiteralAndColouredForBothNotificationPaths(boolean fallback) throws Exception {
        config.setFriendOnlineMessage("&BCustom join {PLAYER} <red>");
        config.setFriendOfflineMessage("&7Custom quit {PLAYER} <red>");
        var listener = new SocialListener();
        if (fallback) {
            inject(listener, "friendService", friends);
            inject(listener, "messages", messages);
        }
        fire(listener, true, fallback);
        fire(listener, false, fallback);
        for (var recipient : List.of(english, chinese)) {
            assertThat(recipient.nextComponentMessage()).isEqualTo(Component.text("Custom join Arriving <red>", NamedTextColor.AQUA));
            assertThat(recipient.nextComponentMessage()).isEqualTo(Component.text("Custom quit Arriving <red>", NamedTextColor.GRAY));
        }
        assertNoNotices();
    }

    @Test
    void quitInvalidatesCachedFriendsEvenWhenOfflineNoticesAreDisabled() {
        config.setNotifyFriendOffline(false);
        var cached = friends.getFriends(arrival.getUniqueId());
        assertThat(cached).hasSize(2);
        module.getDataOperator(FriendshipData.class).query().where("player_uuid").eq(arrival.getUniqueId().toString()).delete();
        assertThat(friends.getFriends(arrival.getUniqueId())).isSameAs(cached);
        fire(null, false, false);
        assertThat(friends.getFriends(arrival.getUniqueId())).isEmpty();
        assertNoNotices();
    }

    private void link(PlayerMock recipient) {
        assertThat(friends.sendRequest(arrival, recipient)).isTrue();
        assertThat(friends.acceptRequest(recipient, arrival.getName())).isTrue();
    }

    private void fire(SocialListener fallback, boolean join, boolean local) {
        if (join) {
            var event = new PlayerJoinEvent(arrival, Component.empty());
            if (local) fallback.onPlayerJoin(event);
            else server.getPluginManager().callEvent(event);
        } else {
            var event = new PlayerQuitEvent(arrival, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED);
            if (local) fallback.onPlayerQuit(event);
            else server.getPluginManager().callEvent(event);
        }
    }

    private void assertNoNotices() {
        for (var player : List.of(arrival, english, chinese, stranger)) {
            assertThat(player.nextComponentMessage()).as(player.getName()).isNull();
        }
    }

    private static void inject(SocialListener listener, String name, Object value) throws Exception {
        var field = SocialListener.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(listener, value);
    }
}
