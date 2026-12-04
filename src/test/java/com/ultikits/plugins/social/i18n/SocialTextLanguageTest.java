package com.ultikits.plugins.social.i18n;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.gui.SocialMenus;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSlot;
import java.util.Locale;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class SocialTextLanguageTest {
    @Autowired private Messages messages;
    @Autowired private SocialMenus menus;

    @ParameterizedTest
    @CsvSource({
        "en, You have no friends yet. Use /friend add <player> to add one, Friend List (0/50), Blacklist Management (0), Your blacklist is empty",
        "zh, 你还没有好友，使用 /friend add <玩家> 添加好友, 好友列表 (0/50), 黑名单管理 (0), 黑名单为空"
    })
    void commandsAndBothMenusLocaliseForTheSameClient(String lang, String emptyList, String friendsTitle,
            String blockTitle, String emptyBlock, ServerMock server) {
        var player = server.addPlayer("Player" + lang);
        player.setLocale(Locale.forLanguageTag(lang));
        player.setOp(true);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        assertThat(server.dispatchCommand(player, "friend list")).isTrue();
        var assertion = new MessageAssertions(messages);
        var key = messages.key("social.list.empty");
        assertion.assertMessage(player, key);
        var plain = PlainTextComponentSerializer.plainText();
        assertThat(plain.serialize(messages.render(key, player))).isEqualTo(emptyList);
        assertThat(player.nextComponentMessage()).isNull();
        var friends = menus.openFriends(player);
        var time = new TestTime(server);
        time.advanceTicks(1);
        assertThat(plain.serialize(messages.render(friends.current().title(), player))).isEqualTo(friendsTitle);
        var blacklist = menus.openBlacklist(player);
        time.advanceTicks(1);
        assertThat(plain.serialize(messages.render(blacklist.current().title(), player))).isEqualTo(blockTitle);
        var empty = blacklist.current().item(GridSlot.ofIndex(22)).orElseThrow().icon();
        assertThat(plain.serialize(messages.render(empty.name(), player))).isEqualTo(emptyBlock);
    }
}
