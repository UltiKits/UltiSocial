package com.ultikits.plugins.social.config;

import com.ultikits.ultitools.annotations.Bean;
import com.ultikits.ultitools.annotations.Configuration;

import java.time.Clock;

@Configuration
public class SocialTimeConfiguration {
    @Bean
    public Clock socialClock() {
        return Clock.systemUTC();
    }
}
