package com.ultikits.plugins.social.gui;

import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.testkit.ui.TestLayout;
import org.bukkit.entity.Player;
import java.util.concurrent.locks.LockSupport;

public record DialogSteps(TestDialogs dialogs, TestTime time, Player player) {
    public void settle() {
        for (int i = 0; i < 16; i++) {
            time.advanceTicks(1);
            LockSupport.parkNanos(2_000_000L);
        }
    }
    public TestLayout<?> layout() {
        return dialogs.layout(player).orElseThrow(() -> new AssertionError(dialogs.current(player)
            .map(d -> d.title() + d.body() + d.buttons()).orElse("no dialog")));
    }
    public String key(String prefix) {
        return layout().targets().stream().map(TestLayout.Target::key)
            .filter(k -> k != null && k.startsWith(prefix)).findFirst()
            .orElseThrow(() -> new AssertionError(layout().targets()));
    }
    public void click(String prefix) {
        dialogs.clickKey(player, key(prefix));
        settle();
    }
    public void answer(boolean yes) {
        dialogs.click(player, yes);
        settle();
    }
}
