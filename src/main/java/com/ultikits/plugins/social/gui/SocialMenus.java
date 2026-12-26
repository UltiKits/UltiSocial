package com.ultikits.plugins.social.gui;

import com.ultikits.plugins.social.entity.BlacklistData;
import com.ultikits.plugins.social.entity.FriendshipData;
import com.ultikits.plugins.social.service.FriendService;
import com.ultikits.plugins.social.config.ConfigTextDefaults;
import com.ultikits.plugins.social.util.Presence;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.services.TeleportService;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.ClickKind;
import com.ultikits.ultitools.ui.Grid;
import com.ultikits.ultitools.ui.GridAction;
import com.ultikits.ultitools.ui.GridClick;
import com.ultikits.ultitools.ui.GridItem;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.GridSlot;
import com.ultikits.ultitools.ui.UiService;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class SocialMenus {
    private static final int PAGE_SIZE = 45;

    @Autowired private FriendService friends;
    @Autowired private Messages messages;
    @Autowired private UiService ui;
    @Autowired private Scheduler scheduler;
    @Autowired(required = false) private TeleportService teleportService;

    public GridSession openFriends(Player viewer) {
        return ui.show(viewer, new FriendList(viewer).grid());
    }

    public GridSession openBlacklist(Player viewer) {
        return ui.show(viewer, new BlockList(viewer).grid());
    }

    private Text message(String key, Arg... args) {
        return Text.of(messages.key(key), args);
    }

    private ItemSpec.Builder head(UUID uuid, Player target, Player viewer, Text displayName) {
        // Bukkit.createProfile(uuid) would return the live profile of an online player.
        var profile = target != null && target.isOnline()
            ? ResolvableProfile.resolvableProfile(target.getPlayerProfile())
            : ResolvableProfile.resolvableProfile().uuid(uuid).build();
        return ItemSpec.builder(Material.PLAYER_HEAD)
            .data(DataComponentTypes.PROFILE, profile)
            .data(DataComponentTypes.CUSTOM_NAME, messages.render(displayName, viewer));
    }

    private static void set(Grid.Builder grid, int slot, ItemSpec item, GridAction action) {
        grid.set(GridSlot.ofIndex(slot), action == null ? GridItem.of(item) : GridItem.of(item, action));
    }

    private static ItemSpec icon(Material material, Text name, Text... lore) {
        return ItemSpec.builder(material).name(name).lore(List.of(lore)).build();
    }

    private static String formatTime(long timestamp, String pattern) {
        return new SimpleDateFormat(pattern).format(new Date(timestamp));
    }

    private abstract class Menu<Row> {
        final Player viewer;
        final Material filler;
        List<Row> entries;
        int page;

        Menu(Player viewer, Material filler, List<Row> entries) {
            this.viewer = viewer;
            this.filler = filler;
            this.entries = entries;
        }

        final Grid grid() {
            int pages = Math.max(1, Math.ceilDiv(entries.size(), PAGE_SIZE));
            Grid.Builder grid = Grid.builder(title(), 6);
            int offset = page * PAGE_SIZE;
            for (int index = offset; index < Math.min(offset + PAGE_SIZE, entries.size()); index++) {
                addEntry(grid, index - offset, entries.get(index));
            }
            ItemSpec pane = icon(filler, Text.plain(" "));
            for (int slot = PAGE_SIZE; slot < 54; slot++) {
                set(grid, slot, pane, null);
            }
            if (page > 0) {
                set(grid, 45, icon(Material.ARROW, message("social.gui.prev.page")), click -> movePage(click, -1));
            }
            if (page < pages - 1) {
                set(grid, 53, icon(Material.ARROW, message("social.gui.next.page")), click -> movePage(click, 1));
            }
            navigation(grid, message("social.gui.page", Arg.number("page", page + 1), Arg.number("total", pages)));
            return grid.build();
        }

        private void movePage(GridClick click, int delta) {
            int next = page + delta;
            if (next >= 0 && (delta < 0 || next < Math.ceilDiv(entries.size(), PAGE_SIZE))) {
                page = next;
                click.session().update(grid());
            }
        }

        final void refresh(GridSession session, List<Row> updated) {
            entries = updated;
            page = Math.min(page, Math.max(0, Math.ceilDiv(entries.size(), PAGE_SIZE) - 1));
            session.update(grid());
        }

        abstract Text title();

        abstract void addEntry(Grid.Builder grid, int slot, Row entry);

        abstract void navigation(Grid.Builder grid, Text pageNumber);
    }

    private Text friendTitle(int count) {
        return ConfigTextDefaults.GUI_TITLE.title(messages, friends.getConfig().getGuiTitle(),
            count, friends.getConfig().getMaxFriends());
    }

    private final class FriendList extends Menu<FriendshipData> {
        FriendList(Player viewer) {
            super(viewer, Material.GRAY_STAINED_GLASS_PANE, friends.getFriends(viewer.getUniqueId()));
        }

        @Override
        Text title() {
            return friendTitle(entries.size());
        }

        @Override
        void addEntry(Grid.Builder grid, int slot, FriendshipData entry) {
            UUID uuid = UUID.fromString(entry.getFriendUuid());
            Player target = friends.findOnlineFriend(viewer, uuid);
            boolean online = target != null;
            String nickname = entry.getNickname();
            Component name = Component.text(nickname == null ? entry.getFriendName() : nickname,
                    online ? NamedTextColor.GREEN : NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false);
            Text marker = entry.isFavorite() ? message("social.gui.favorite.star") : Text.plain("");
            Text suffix = nickname == null ? Text.plain("")
                : message("social.gui.nickname", Arg.string("player", entry.getFriendName()));
            Text displayName = message("social.gui.friend.name", Arg.component("player", name),
                Arg.text("favorite", marker), Arg.text("nickname", suffix));
            ItemSpec.Builder item = head(uuid, target, viewer, displayName)
                .addLore(message(online ? "social.status.online" : "social.status.offline"));
            if (target != null) {
                item.addLore(message("social.gui.world", Arg.string("world", target.getWorld().getName())));
                String mode = "social.gamemode." + target.getGameMode().name().toLowerCase(Locale.ROOT);
                item.addLore(message("social.gui.mode", Arg.text("mode", message(mode))));
            }
            item.addLore(message("social.gui.added.time", Arg.string("time", formatTime(entry.getCreatedTime(), "yyyy-MM-dd"))))
                .addLore(Text.plain(""));
            if (online && friends.getConfig().isTpToFriendEnabled()) {
                item.addLore(message("social.gui.click.tp"));
            }
            item.addLore(message(online ? "social.gui.click.msg" : "social.gui.click.remove.offline"))
                .addLore(message(entry.isFavorite() ? "social.gui.click.unfavorite" : "social.gui.click.favorite"))
                .addLore(message("social.gui.click.remove.shift"));
            set(grid, slot, item.build(), click -> friendClicked(click, entry, uuid));
        }

        @Override
        void navigation(Grid.Builder grid, Text pageNumber) {
            int requests = friends.getPendingRequests(viewer.getUniqueId()).size();
            if (requests > 0) {
                set(grid, 47, icon(Material.WRITABLE_BOOK, message("social.gui.requests", Arg.number("count", requests)),
                    message("social.gui.click.view")), this::requestsClicked);
            }
            set(grid, 49, icon(Material.BOOK, pageNumber), null);
        }

        private void requestsClicked(GridClick click) {
            // The last request can expire or be answered while the button is on screen.
            if (friends.getPendingRequests(viewer.getUniqueId()).isEmpty()) {
                click.session().update(grid());
                return;
            }
            click.session().close();
            scheduler.entity(viewer).runLater(Ticks.of(1), () -> viewer.performCommand("friend requests"));
        }

        private void friendClicked(GridClick click, FriendshipData entry, UUID uuid) {
            String name = entry.getFriendName();
            switch (click.kind()) {
                case SHIFT_LEFT -> {
                    friends.toggleFavoriteByUuid(viewer.getUniqueId(), uuid);
                    friends.clearCache(viewer.getUniqueId());
                    refresh(click.session(), friends.getFriends(viewer.getUniqueId()));
                    messages.send(viewer, messages.key("social.favorite.updated"));
                }
                case LEFT -> teleport(click, uuid, name);
                case RIGHT -> {
                    click.session().close();
                    if (friends.refuseIfBlocked(viewer, uuid, name)) {
                        return;
                    }
                    String key = Presence.find(viewer, uuid) == null ? "social.friend.not.online" : "social.msg.use.command";
                    messages.send(viewer, messages.key(key), Arg.string("player", name));
                }
                case SHIFT_RIGHT -> {
                    click.session().close();
                    friends.removeFriendIfPresent(viewer, uuid);
                }
                default -> { }
            }
        }

        private void teleport(GridClick click, UUID uuid, String name) {
            if (friends.refuseIfBlocked(viewer, uuid, name)) {
                click.session().close();
                return;
            }
            if (Presence.find(viewer, uuid) == null) {
                messages.send(viewer, messages.key("social.friend.not.online"), Arg.string("player", name));
                return;
            }
            if (!friends.getConfig().isTpToFriendEnabled()) {
                return;
            }
            if (!friends.canTeleport(viewer.getUniqueId())) {
                messages.send(viewer, messages.key("social.tp.cooldown"),
                    Arg.number("seconds", friends.getRemainingCooldown(viewer.getUniqueId())));
                return;
            }
            scheduler.entity(viewer).runLater(Ticks.of(1), () -> {
                if (!friends.canTeleport(viewer.getUniqueId())) {
                    return;
                }
                Player target = Presence.find(viewer, uuid);
                if (target == null || !target.isOnline()) {
                    click.session().close();
                    messages.send(viewer, messages.key("social.friend.not.online"), Arg.string("player", name));
                    return;
                }
                if (!friends.validateTeleportFriendship(viewer, uuid, name)) {
                    click.session().close();
                    return;
                }
                click.session().close();
                friends.teleportToFriend(viewer, target, name, teleportService);
            });
        }
    }

    private final class BlockList extends Menu<BlacklistData> {
        BlockList(Player viewer) {
            super(viewer, Material.BLACK_STAINED_GLASS_PANE, friends.getBlacklist(viewer.getUniqueId()));
        }

        @Override
        Text title() {
            return message("social.gui.blocklist.title", Arg.number("count", entries.size()));
        }

        @Override
        void addEntry(Grid.Builder grid, int slot, BlacklistData entry) {
            String name = entry.getBlockedName();
            UUID uuid = UUID.fromString(entry.getBlockedUuid());
            Text displayName = message("social.gui.block.name", Arg.string("player", name));
            ItemSpec.Builder item = head(uuid, Presence.find(viewer, uuid), viewer, displayName)
                .addLore(message("social.gui.blocked.time", Arg.string("time", formatTime(entry.getCreatedTime(), "yyyy-MM-dd HH:mm"))));
            if (entry.getReason() != null && !entry.getReason().isEmpty()) {
                item.addLore(message("social.gui.block.reason", Arg.string("reason", entry.getReason())));
            }
            item.addLore(Text.plain("")).addLore(message("social.gui.click.unblock"))
                .addLore(message("social.gui.unblock.hint"));
            set(grid, slot, item.build(), click -> unblock(click, uuid, name));
        }

        @Override
        void navigation(Grid.Builder grid, Text pageNumber) {
            set(grid, 47, icon(Material.BOOK, message("social.gui.back"), message("social.gui.click.back")), click -> {
                click.session().close();
                openFriends(viewer);
            });
            set(grid, 49, icon(Material.PAPER, pageNumber,
                message("social.gui.blocked.total", Arg.number("count", entries.size()))), null);
            if (entries.isEmpty()) {
                set(grid, 22, icon(Material.EMERALD, message("social.gui.blocklist.empty.name"),
                    message("social.gui.blocklist.empty.hint")), null);
            }
        }

        private void unblock(GridClick click, UUID uuid, String name) {
            if (click.kind() != ClickKind.LEFT && click.kind() != ClickKind.SHIFT_LEFT) {
                return;
            }
            if (friends.removeFromBlacklist(viewer.getUniqueId(), uuid)) {
                messages.send(viewer, messages.key("social.player.unblocked"), Arg.string("player", name));
                friends.clearCache(viewer.getUniqueId());
                refresh(click.session(), friends.getBlacklist(viewer.getUniqueId()));
            } else {
                messages.send(viewer, messages.key("social.unblock.failed"));
            }
        }
    }
}
