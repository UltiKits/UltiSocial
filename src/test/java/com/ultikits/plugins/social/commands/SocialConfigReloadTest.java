package com.ultikits.plugins.social.commands;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import java.nio.file.Path;
import java.util.Locale;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiSocial.class, config = @ConfigOverride(module = UltiSocial.class,
    entity = SocialConfig.class, key = "tp_to_friend.enabled", value = "true"))
class SocialConfigReloadTest {
    @Autowired private UltiSocial module;
    @Autowired private SocialConfig config;
    @Autowired private FriendService friends;
    @Autowired private Messages messages;

    @Test
    void inPlaceReloadOfTpToFriendEnabledIsObserved(ServerMock server) throws Exception {
        var player = server.addPlayer("Tester1");
        player.setOp(true);
        player.setLocale(Locale.SIMPLIFIED_CHINESE);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        assertThat(friends.getConfig()).isSameAs(config);
        assertThat(config.isTpToFriendEnabled()).isTrue();
        var assertions = new MessageAssertions(messages);
        assertThat(server.dispatchCommand(player, "friend tp NoSuchFriend01")).isTrue();
        assertions.assertMessage(player, messages.key("social.not.friend"), string("player", "NoSuchFriend01"));
        assertThat(player.nextComponentMessage()).isNull();

        var file = Path.of(module.getResourceFolderPath(), "config/social.yml").toFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("tp_to_friend.enabled", false);
        yaml.save(file);
        assertThat(server.dispatchCommand(server.getConsoleSender(), "ul reload UltiSocial")).isTrue();

        assertThat(friends.getConfig()).isSameAs(config);
        assertThat(config.isTpToFriendEnabled()).isFalse();
        assertThat(server.dispatchCommand(player, "friend tp NoSuchFriend01")).isTrue();
        assertions.assertMessage(player, messages.key("social.tp.disabled"));
        assertThat(player.nextComponentMessage()).isNull();
    }
}
