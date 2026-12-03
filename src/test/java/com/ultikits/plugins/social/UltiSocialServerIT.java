package com.ultikits.plugins.social;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsServerTest
class UltiSocialServerIT {
    @Test
    void packagedModuleRegistersEveryAliasAndRefusesPlayerCommandsFromConsole(RealServer server) {
        server.assertModuleLoaded("UltiSocial");
        for (String label : new String[]{"friend", "friends", "f"}) {
            server.assertCommandRegistered(label);
            assertThat(server.console(label + " help")).containsAnyOf(
                "This command can only be performed in GAME!", "只有游戏内可以执行这个指令！");
        }
        server.assertNoErrors();
    }
}
