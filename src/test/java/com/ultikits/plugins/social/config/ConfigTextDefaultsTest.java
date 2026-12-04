package com.ultikits.plugins.social.config;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigTextDefaultsTest {
    @ParameterizedTest
    @MethodSource("historicalDefaults")
    void recognisesExactHistoricalDefaultsOnly(ConfigTextDefaults setting, String english, String chinese) {
        assertThat(setting.isBuiltIn(null)).isTrue();
        assertThat(setting.isBuiltIn(english)).isTrue();
        assertThat(setting.isBuiltIn(chinese)).isTrue();
        assertThat(setting.isBuiltIn(english + " ")).isFalse();
        assertThat(setting.isBuiltIn(chinese + "!")).isFalse();
        assertThat(setting.isBuiltIn("")).isFalse();
    }

    @Test
    void fixtureNamesEveryTextSetting() {
        assertThat(historicalDefaults().map(row -> (ConfigTextDefaults) row.get()[0]))
            .containsExactlyInAnyOrder(ConfigTextDefaults.values());
    }

    private static Stream<Arguments> historicalDefaults() {
        return Stream.of(
            Arguments.of(ConfigTextDefaults.GUI_TITLE,
                "&6Friend List &7({COUNT}/{MAX})", "&6好友列表 &7({COUNT}/{MAX})"),
            Arguments.of(ConfigTextDefaults.FRIEND_ADDED_MESSAGE,
                "&aYou and {PLAYER} are now friends!", "&a你和 {PLAYER} 成为了好友！"),
            Arguments.of(ConfigTextDefaults.FRIEND_REMOVED_MESSAGE,
                "&cYou have removed {PLAYER} from your friends", "&c你已删除好友 {PLAYER}"),
            Arguments.of(ConfigTextDefaults.FRIEND_ONLINE_MESSAGE,
                "&aYour friend {PLAYER} is now online!", "&a你的好友 {PLAYER} 上线了！"),
            Arguments.of(ConfigTextDefaults.FRIEND_OFFLINE_MESSAGE,
                "&7Your friend {PLAYER} has gone offline", "&7你的好友 {PLAYER} 下线了"),
            Arguments.of(ConfigTextDefaults.REQUEST_SENT_MESSAGE,
                "&aFriend request sent to {PLAYER}!", "&a已向 {PLAYER} 发送好友请求！"),
            Arguments.of(ConfigTextDefaults.REQUEST_RECEIVED_MESSAGE,
                "&e{PLAYER} wants to be your friend! Type /friend accept {PLAYER} to accept", "&e{PLAYER} 想和你成为好友！输入 /friend accept {PLAYER} 接受"),
            Arguments.of(ConfigTextDefaults.REQUEST_DENIED_MESSAGE,
                "&cYou denied {PLAYER}'s friend request", "&c已拒绝 {PLAYER} 的好友请求"),
            Arguments.of(ConfigTextDefaults.MAX_FRIENDS_MESSAGE,
                "&cYou have reached the maximum number of friends!", "&c你的好友数量已达上限！"),
            Arguments.of(ConfigTextDefaults.ALREADY_FRIENDS_MESSAGE,
                "&cYou are already friends with {PLAYER}!", "&c你已经和 {PLAYER} 是好友了！"),
            Arguments.of(ConfigTextDefaults.BLOCKED_MESSAGE,
                "&cCannot perform friend operations with {PLAYER} due to blacklist", "&c无法与 {PLAYER} 进行好友操作，因为存在黑名单关系"));
    }
}
