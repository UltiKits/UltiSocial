package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.UltiSocial;
import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSlot;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class BlacklistUnblockFailureTest {
    @Autowired private SocialMenus menus;
    @Autowired private Messages messages;
    @Autowired private FriendService friends;

    @ConfigureTestBeans
    static void replaceFriendService(BeanOverrides beans) {
        beans.replace(UltiSocial.class, FriendService.class, new UnblockFailure());
    }

    @Test
    void failedUnblockShowsOneErrorAndLeavesTheCurrentListOpen(ServerMock server) {
        var player = server.addPlayer("Viewer");
        player.setLocale(Locale.US);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        var time = new TestTime(server);
        var session = menus.openBlacklist(player);
        time.advanceTicks(1);
        var entry = session.current().item(GridSlot.ofIndex(0)).orElseThrow();
        var event = new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER,
            0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(event);
        time.advanceTicks(1);
        assertThat(event.isCancelled()).isTrue();
        assertThat(session.isOpen()).isTrue();
        assertThat(session.current().item(GridSlot.ofIndex(0))).containsSame(entry);
        var failure = (UnblockFailure) friends;
        assertThat(failure.attempted).containsExactly(failure.blocked);
        new MessageAssertions(messages).assertMessage(player, messages.key("social.unblock.failed"));
        assertThat(player.nextComponentMessage()).isNull();
    }

    private static final class UnblockFailure extends FriendService {
        private final UUID blocked = UUID.randomUUID();
        private final List<UUID> attempted = new java.util.ArrayList<>();
        private final SocialConfig config = new SocialConfig("unused.yml");

        @Override
        public SocialConfig getConfig() {
            return config;
        }

        @Override
        public void updateStoredNames(Player player) {
            // This stand-in has no tables.
        }

        @Override
        public List<BlacklistData> getBlacklist(UUID viewer) {
            return List.of(BlacklistData.create(viewer, blocked, "Blocked", null, 1L));
        }

        @Override
        public boolean removeFromBlacklist(UUID viewer, UUID target) {
            attempted.add(target);
            return false;
        }
    }
}
