package com.ultikits.plugins.social.i18n;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class UltiSocialLanguageCatalogueTest {
    private static final String RETIRED_WRITE_BACK_KEY = "social.log.config.default.save.failed";
    private static final Pattern KEY = Pattern.compile("social(?:\\.[a-z]+)+");
    private static final Pattern SOURCE_LITERAL = Pattern.compile("\"\\{?(social(?:\\.[a-z]+)+)\\}?\"");
    private static final Pattern LEGACY_COLOUR = Pattern.compile("(?i)§|&[0-9a-fk-or](?![a-z])");
    private static final Pattern PARAMETER = Pattern.compile(
        "(?<!\\\\)<(player|sender|receiver|message|prefix|count|max|world|mode|time|page|total|reason|file|key|seconds|favorite|status|nickname|name|view)>");

    @Autowired private Messages messages;

    @Test
    void bothCataloguesLoadEveryKeyWithMatchingParameterCountsAndNoLegacyColours() {
        var english = entries("en");
        var chinese = entries("zh");
        assertThat(english).containsKey("social.command.description");
        assertThat(chinese).hasSameSizeAs(english).containsOnlyKeys(english.keySet());
        english.forEach((key, en) -> {
            assertThat(key).matches(KEY);
            assertThat(chinese.get(key)).isNotBlank();
            assertThat(en).isNotBlank();
            assertThat(LEGACY_COLOUR.matcher(en).find()).as(key).isFalse();
            assertThat(LEGACY_COLOUR.matcher(chinese.get(key)).find()).as(key).isFalse();
            assertThat(parameters(en)).as(key).isEqualTo(parameters(chinese.get(key)));
            assertThat(messages.isDefined(messages.key(key), Locale.ENGLISH)).as(key).isTrue();
            assertThat(messages.isDefined(messages.key(key), Locale.SIMPLIFIED_CHINESE)).as(key).isTrue();
        });
        assertThat(parameters(english.get("social.request.received"))).containsEntry("player", 2L);
    }

    /** Names of keys, tables and settings keep the old word. What players and operators read does not. */
    @Test
    void englishTextSaysBlocklistEverywhere() {
        assertThat(entries("en").values()).noneMatch(text -> text.toLowerCase(Locale.ROOT).contains("blacklist"))
            .anyMatch(text -> text.contains("blocklist"));
    }

    /** Names of keys, tables and settings keep the old word. What players and operators read does not. */
    @Test
    void englishTextSaysBlocklistEverywhere() {
        assertThat(entries("en").values()).noneMatch(text -> text.toLowerCase(Locale.ROOT).contains("blacklist"))
            .anyMatch(text -> text.contains("blocklist"));
    }

    @Test
    void codeAndActiveLegacyMappingsUseCatalogueKeysAndRetiredWriteBackIsOnlyDocumented() throws Exception {
        var english = entries("en");
        var root = I18nSourceScanner.moduleRoot();
        try (var files = Files.walk(root.resolve("src/main/java"))) {
            var sources = files.filter(path -> path.toString().endsWith(".java")).toList();
            assertThat(sources).isNotEmpty();
            for (var source : sources) {
                var matches = SOURCE_LITERAL.matcher(Files.readString(source));
                matches.results().forEach(match -> assertThat(english).as(source.toString()).containsKey(match.group(1)));
            }
        }
        var table = Pattern.compile("(?m)^\\| `(social(?:\\.[a-z]+)+)` \\|")
            .matcher(Files.readString(root.resolve("docs/migration-6x-to-7x.md")))
            .results().map(match -> match.group(1)).toList();
        assertThat(table).hasSize(81).doesNotHaveDuplicates().contains(RETIRED_WRITE_BACK_KEY);
        assertThat(english).doesNotContainKey(RETIRED_WRITE_BACK_KEY);
        assertThat(table).filteredOn(key -> !key.equals(RETIRED_WRITE_BACK_KEY)).allMatch(english::containsKey);
        assertThat(english).containsKeys("social.gamemode.survival", "social.gamemode.creative",
            "social.gamemode.adventure", "social.gamemode.spectator");
    }

    static Map<String, String> entries(String code) {
        var input = Objects.requireNonNull(UltiSocial.class.getResourceAsStream("/messages/" + code + ".yml"));
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
            return yaml.getKeys(true).stream().filter(yaml::isString).collect(Collectors.toMap(
                Function.identity(), yaml::getString, (left, right) -> left, TreeMap::new));
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    private static Map<String, Long> parameters(String template) {
        return PARAMETER.matcher(template).results().collect(Collectors.groupingBy(
            match -> match.group(1), Collectors.counting()));
    }
}
