package com.ultikits.plugins.social;

import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class UltiSocialRemovedKeyEndToEndTest {
    @Autowired private UltiSocial module;
    @Autowired private SocialConfig config;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void warnsOnceAtEachEntryPointOnlyIfTheRemovedKeyRemains(boolean containsRemovedKey) throws Exception {
        var framework = (JavaPlugin) Bukkit.getPluginManager().getPlugin("UltiTools");
        framework.getConfig().set("fallback-language", "en");
        var file = module.operatorConfigFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        assertThat(yaml.contains("tp_to_friend.enabled")).isTrue();
        assertThat(config.isTpToFriendEnabled()).isTrue();
        yaml.set("notifications.friend_join_world", containsRemovedKey ? Boolean.TRUE : null);
        yaml.save(file);
        for (boolean reload : new boolean[]{false, true}) {
            try (var log = new SocialTestLog()) {
                if (reload) {
                    module.reloadSelf();
                    assertThat(config.isTpToFriendEnabled()).isTrue();
                } else {
                    assertThat(module.registerSelf()).isTrue();
                    assertThat(log.messages(Level.INFO)).containsExactly("UltiSocial has been enabled!");
                }
                if (containsRemovedKey) {
                    assertThat(log.messages(Level.WARNING)).singleElement().satisfies(message ->
                        assertThat(message).contains(file.getPath(), "'notifications.friend_join_world'"));
                } else {
                    assertThat(log.messages(Level.WARNING)).isEmpty();
                }
            }
        }
        var written = YamlConfiguration.loadConfiguration(file);
        assertThat(written.contains("tp_to_friend.enabled")).isTrue();
        assertThat(written.getBoolean("tp_to_friend.enabled")).isTrue();
        assertThat(written.contains("notifications.friend_join_world")).isEqualTo(containsRemovedKey);
    }
}
