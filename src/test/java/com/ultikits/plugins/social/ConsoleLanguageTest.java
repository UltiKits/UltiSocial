package com.ultikits.plugins.social;

import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@UltiToolsTest(UltiSocial.class)
class ConsoleLanguageTest {
    @Autowired private UltiSocial module;

    @BeforeEach
    void useChinese() {
        ((JavaPlugin) Bukkit.getPluginManager().getPlugin("UltiTools"))
            .getConfig().set("fallback-language", "zh");
    }

    @Test
    void enableAndRemovedKeyAreReportedInChinese() throws Exception {
        var file = module.operatorConfigFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("notifications.friend_join_world", true);
        yaml.save(file);
        try (var log = new SocialTestLog()) {
            assertThat(module.registerSelf()).isTrue();
            assertThat(log.messages(Level.INFO)).containsExactly("UltiSocial 已启用！");
            assertThat(log.messages(Level.WARNING)).singleElement().satisfies(line ->
                assertThat(line).contains(file.getPath(), "notifications.friend_join_world", "UltiKits/UltiSocial#21")
                    .doesNotContain("no longer reads"));
        }
    }

    @Test
    void aFailingAdvisoryFileLookupIsNonfatalAndReportedInChinese() {
        try (var log = new SocialTestLog()) {
            assertThatCode(() -> module.warnAboutRemovedConfigKeys(() -> {
                throw new UncheckedIOException(new IOException("disk unavailable"));
            })).doesNotThrowAnyException();
            assertThat(log.messages(Level.WARNING)).singleElement().satisfies(line ->
                assertThat(line).contains("config/social.yml", "无法").doesNotContain("Could not check"));
        }
    }
}
