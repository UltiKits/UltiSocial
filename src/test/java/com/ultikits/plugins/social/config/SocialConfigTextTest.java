package com.ultikits.plugins.social.config;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.gui.DialogSteps;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static com.ultikits.ultitools.text.Arg.string;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class SocialConfigTextTest {
    private static final List<String> TEXT_PATHS = List.of("gui_title", "messages.friend_added", "messages.friend_removed",
        "messages.friend_online", "messages.friend_offline", "messages.request_sent", "messages.request_received",
        "messages.request_denied", "messages.max_friends_reached", "messages.already_friends", "messages.blocked");

    @Autowired private UltiSocial module;
    @Autowired private SocialConfig config;
    @Autowired private FriendService friends;
    @Autowired private SocialMenus menus;
    @Autowired private Messages messages;
    private Path file;
    private byte[] original;

    @BeforeEach
    void rememberConfig() throws Exception {
        file = Path.of(module.getResourceFolderPath(), "config/social.yml");
        original = Files.readAllBytes(file);
    }

    @AfterEach
    void restoreConfig() throws Exception {
        if (!Arrays.equals(Files.readAllBytes(file), original)) {
            Files.write(file, original);
            module.reloadSelf();
        }
    }

    @Test
    void everyTextEntryKeepsItsRequiredStringContract() {
        assertThat(Arrays.stream(SocialConfig.class.getDeclaredFields()).filter(field -> field.isAnnotationPresent(NotEmpty.class))
            .map(field -> field.getAnnotation(ConfigEntry.class).path())).containsExactlyInAnyOrderElementsOf(TEXT_PATHS);
        assertThat(Arrays.stream(SocialConfig.class.getDeclaredFields()).map(Field::getName))
            .doesNotContain("playerBlockedMessage", "playerUnblockedMessage");
    }

    @Test
    void bothLegacyLanguagesAndCustomValuesStayUnchangedAcrossEnableAndReload() throws Exception {
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        yaml.set("messages.request_sent", "&aFriend request sent to {PLAYER}!");
        yaml.set("messages.request_denied", "&cNo thanks, {PLAYER}");
        yaml.save(file.toFile());
        var fallback = ((JavaPlugin) Bukkit.getPluginManager().getPlugin("UltiTools")).getConfig();
        for (var language : List.of("en", "zh", "en")) {
            fallback.set("fallback-language", language);
            assertThat(module.registerSelf()).isTrue();
            module.reloadSelf();
            var actual = YamlConfiguration.loadConfiguration(file.toFile());
            for (String key : TEXT_PATHS) {
                assertThat(actual.getString(key)).as(key).isEqualTo(yaml.getString(key));
            }
        }
    }

    @Test
    void legacyEnglishStockFollowsTheChineseRecipientWhileCustomConfigIsUsedLiterally(ServerMock server, TestDialogs dialogs) throws Exception {
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        yaml.set("messages.request_sent", "&aFriend request sent to {PLAYER}!");
        yaml.set("messages.request_received", "&dCustom <red> {PLAYER}");
        yaml.set("gui_title", "&bViewing {COUNT} / {MAX}");
        yaml.save(file.toFile());
        module.reloadSelf();
        var sender = server.addPlayer("Sender");
        var receiver = server.addPlayer("Receiver");
        sender.setLocale(Locale.SIMPLIFIED_CHINESE);
        receiver.setLocale(Locale.US);
        drain(sender);
        drain(receiver);
        assertThat(friends.sendRequest(sender, receiver)).isTrue();
        new MessageAssertions(messages).assertMessage(sender, messages.key("social.request.sent"), string("player", "Receiver"));
        com.ultikits.plugins.social.RequestNotice.assertNext(messages, receiver, "Sender",
            com.ultikits.ultitools.text.Text.literal(Component.text("Custom <red> Sender", NamedTextColor.LIGHT_PURPLE)));
        receiver.setOp(true);
        menus.openFriends(receiver);
        new DialogSteps(dialogs, new com.ultikits.ultitools.testkit.time.TestTime(server), receiver).settle();
        assertThat(dialogs.current(receiver).orElseThrow().title()).isEqualTo("Viewing 0 / " + config.getMaxFriends());
        var actual = YamlConfiguration.loadConfiguration(file.toFile());
        for (String key : TEXT_PATHS) {
            assertThat(actual.getString(key)).as(key).isEqualTo(yaml.getString(key));
        }
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }
}
