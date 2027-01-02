package com.ultikits.plugins.social;

import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Locale;
import java.util.UUID;

/** Runs commands sent through {@code chat} the way the real server does: after the event, unless it was cancelled. */
public final class TypingPlayer extends PlayerMock {
    private final ServerMock server;
    public boolean firstVisit;

    private TypingPlayer(ServerMock server, String name, UUID id) {
        super(server, name, id);
        this.server = server;
    }

    public static TypingPlayer join(ServerMock server, String name, UUID id) {
        var player = new TypingPlayer(server, name, id);
        server.addPlayer(player);
        player.setOp(true);
        player.setLocale(Locale.US);
        return player;
    }

    public static TypingPlayer join(ServerMock server, String name) { return join(server, name, UUID.randomUUID()); }

    @Override public boolean hasPlayedBefore() { return !firstVisit && super.hasPlayedBefore(); }

    @Override public void chat(String message) {
        if (!message.startsWith("/")) {
            super.chat(message);
            return;
        }
        var event = new PlayerCommandPreprocessEvent(this, message);
        server.getPluginManager().callEvent(event);
        if (!event.isCancelled()) server.dispatchCommand(this, event.getMessage().substring(1));
    }
}
