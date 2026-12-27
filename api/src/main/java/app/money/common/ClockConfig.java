package app.money.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
class ClockConfig {
    @Bean
    @Profile("!e2e")
    Clock clock() {
        return Clock.systemUTC();
    }
}
