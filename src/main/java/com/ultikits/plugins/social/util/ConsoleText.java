package com.ultikits.plugins.social.util;

import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class ConsoleText {
    private ConsoleText() {
    }

    public static String render(Messages messages, String key, Arg... arguments) {
        return PlainTextComponentSerializer.plainText().serialize(
            messages.render(messages.key(key), Audience.empty(), arguments));
    }
}
