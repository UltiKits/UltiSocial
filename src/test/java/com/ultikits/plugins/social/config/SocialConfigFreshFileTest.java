package com.ultikits.plugins.social.config;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Files;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a server that installs this module for the first time gets in {@code config/social.yml}.
 * <p>
 * The module ships no {@code social.yml} resource: the framework writes the file from
 * {@link SocialConfig}'s {@code @ConfigEntry} defaults the first time the module boots, so the set of
 * keys in a fresh file IS the module's declared configuration surface. These tests drive the real framework against an empty module folder and read back the file it writes.
 * <p>
 * The file holds the 19 settings {@link SocialConfig} declares, all read by the module. Two more,
 * {@code messages.player_blocked} and {@code messages.player_unblocked}, were declared but read by
 * nothing and are removed (UltiKits/UltiSocial#23); the replies to {@code /friend block} and
 * {@code /friend unblock} come from the language file. The framework writes the eleven message and
 * title settings with the text each shipped with in every earlier version; the module resolves those values at display time.
 * <p>
 * UltiKits/UltiSocial#15: {@code notifications.friend_join_world} declared a "notify when a friend
 * joins your world" feature that was never implemented; per the maintainer's 2026-09-22 decision the
 * setting is removed rather than the feature built (tracked as a request in UltiKits/UltiSocial#21).
 * The assertion is written as what a fresh file must hold, not as what the class must lack, so it
 * runs against the code before the removal and fails there.
 */
@UltiToolsTest(UltiSocial.class)
@DisplayName("a fresh config/social.yml holds exactly the settings SocialConfig declares (UltiKits/UltiSocial#15)")
class SocialConfigFreshFileTest {

    /**
     * Every key a fresh file must hold, in the order {@link SocialConfig} declares them.
     */
    private static final List<String> EXPECTED_KEYS = Arrays.asList(
            "max_friends",
            "request_timeout",
            "notifications.friend_online",
            "notifications.friend_offline",
            "notifications.friend_world_change.enabled",
            "notifications.friend_world_change.cooldown",
            "tp_to_friend.enabled",
            "tp_to_friend.cooldown",
            "gui_title",
            "messages.friend_added",
            "messages.friend_removed",
            "messages.friend_online",
            "messages.friend_offline",
            "messages.request_sent",
            "messages.request_received",
            "messages.request_denied",
            "messages.max_friends_reached",
            "messages.already_friends",
            "messages.blocked");

    @Autowired private UltiSocial module;
    @Autowired private SocialConfig config;
    private byte[] initialFile;

    @BeforeEach
    void snapshotFile() throws Exception {
        initialFile = Files.readAllBytes(file());
    }

    @AfterEach
    void restoreFileIfEdited() throws Exception {
        if (!Arrays.equals(initialFile, Files.readAllBytes(file()))) {
            Files.write(file(), initialFile);
            module.reloadSelf();
        }
    }

    private Path file() {
        return Path.of(module.getResourceFolderPath(), "config/social.yml");
    }

    private YamlConfiguration freshFile() {
        File written = file().toFile();
        assertThat(written).as("control: the framework wrote a fresh file").isFile();
        return YamlConfiguration.loadConfiguration(written);
    }

    @Test
    @DisplayName("POSITIVE CONTROL: the two notification switches this module reads are written")
    void writesTheNotificationSwitchesThatAreRead() throws Exception {
        YamlConfiguration yaml = freshFile();

        assertThat(yaml.contains("notifications.friend_online")).isTrue();
        assertThat(yaml.contains("notifications.friend_offline")).isTrue();
    }

    @Test
    @DisplayName("the notifications section adds opt-in world changes without reviving friend_join_world")
    void notificationsKeepLegacyKeyRemoved() throws Exception {
        YamlConfiguration yaml = freshFile();

        assertThat(yaml.contains("notifications.friend_join_world")).isFalse();
        assertThat(yaml.getConfigurationSection("notifications").getKeys(false))
                .containsExactly("friend_online", "friend_offline", "friend_world_change");
        assertThat(yaml.getBoolean("notifications.friend_world_change.enabled")).isFalse();
        assertThat(yaml.getInt("notifications.friend_world_change.cooldown")).isEqualTo(30);
    }

    @Test
    @DisplayName("the whole file holds exactly the 19 settings SocialConfig declares and FEATURES.md lists, and no other")
    void holdsExactlyTheDocumentedKeys() throws Exception {
        YamlConfiguration yaml = freshFile();

        Set<String> leaves = new java.util.LinkedHashSet<String>();
        for (String key : yaml.getKeys(true)) {
            if (!yaml.isConfigurationSection(key)) {
                leaves.add(key);
            }
        }
        assertThat(leaves).containsExactlyInAnyOrderElementsOf(EXPECTED_KEYS);
        assertThat(leaves).hasSize(19);
    }

    @Test
    @DisplayName("the title and the ten messages are written with the text each shipped with, which is this jar's Chinese text, never blank")
    void textSettingsAreWrittenWithTheirShippedText() throws Exception {
        YamlConfiguration yaml = freshFile();
        SocialConfig defaults = new SocialConfig("unused.yml");
        int settings = 0;
        for (Field field : SocialConfig.class.getDeclaredFields()) {
            var entry = field.getAnnotation(com.ultikits.ultitools.annotations.ConfigEntry.class);
            if (entry != null && field.getType() == String.class) {
                field.setAccessible(true);
                assertThat(yaml.getString(entry.path())).as(entry.path()).isNotBlank().isEqualTo(field.get(defaults));
                settings++;
            }
        }
        assertThat(settings).isEqualTo(11);
    }

    @Test
    @DisplayName("world notification reload reads both keys and preserves operator values")
    void worldNotificationReloadPreservesOperatorContent() throws Exception {
        YamlConfiguration yaml = freshFile();
        File file = file().toFile();
        yaml.set("notifications.friend_join_world", true);
        yaml.set("messages.friend_added", "&dCustom {PLAYER}");
        yaml.save(file);
        byte[] operatorContent = (new String(java.nio.file.Files.readAllBytes(file.toPath()),
                java.nio.charset.StandardCharsets.UTF_8).replace("\n", "\r\n")
                + "# Keep this operator comment\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(file.toPath(), operatorContent);

        module.reloadSelf();
        assertThat(config.isNotifyFriendWorldChange()).as("old true key never opts in").isFalse();
        assertThat(config.getFriendAddedMessage()).isEqualTo("&dCustom {PLAYER}");
        assertThat(YamlConfiguration.loadConfiguration(file).getBoolean("notifications.friend_join_world")).isTrue();

        yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("notifications.friend_world_change.enabled", true);
        yaml.set("notifications.friend_world_change.cooldown", 7);
        yaml.save(file);
        module.reloadSelf();
        assertThat(config.isNotifyFriendWorldChange()).isTrue();
        assertThat(config.getFriendWorldChangeCooldown()).isEqualTo(7);
        assertThat(config.getFriendAddedMessage()).isEqualTo("&dCustom {PLAYER}");
        YamlConfiguration onDisk = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(true)) {
            if (!yaml.isConfigurationSection(key)) {
                assertThat(onDisk.get(key)).as(key).isEqualTo(yaml.get(key));
            }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {-1, 3601})
    void invalidWorldCooldownRefusesLoadWithoutRewritingFile(int invalid) throws Exception {
        YamlConfiguration yaml = freshFile();
        File file = file().toFile();
        yaml.set("notifications.friend_world_change.cooldown", invalid);
        yaml.save(file);
        byte[] before = java.nio.file.Files.readAllBytes(file.toPath());
        org.assertj.core.api.Assertions.assertThatThrownBy(module::reloadSelf)
                .isInstanceOf(com.ultikits.ultitools.exceptions.ConfigurationException.class)
                .hasMessageContaining("friendWorldChangeCooldown").hasMessageContaining("out of range");
        assertThat(java.nio.file.Files.readAllBytes(file.toPath())).isEqualTo(before);
    }

}
