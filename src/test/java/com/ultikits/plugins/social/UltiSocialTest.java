package com.ultikits.plugins.social;

import com.ultikits.plugins.social.config.SocialConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.UltiToolsModule;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiSocial.class)
class UltiSocialTest {
    @Autowired private UltiSocial module;

    @Test
    void doesNotOverrideFrameworkLifecycleTemplates() {
        assertThat(Arrays.stream(UltiSocial.class.getDeclaredMethods()).map(Method::getName))
            .doesNotContain("unregisterSelf", "reloadSelf");
    }

    @Test
    void declaresTheModuleAndScansItsPackage() {
        var annotation = UltiSocial.class.getAnnotation(UltiToolsModule.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.scanBasePackages()).contains("com.ultikits.plugins.social");
    }

    @Test
    void readsTheFileTheFrameworkBinds() {
        var path = SocialConfig.class.getAnnotation(ConfigEntity.class).value();
        assertThat(path).isEqualTo("config/social.yml");
        assertThat(module.operatorConfigPath()).isEqualTo(path);
        assertThat(module.operatorConfigFile()).isFile();
    }
}
