package fr.nordal.itsm;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one source of time of the application: injected wherever "now" matters, so that tests can
 * fix it. Instants are stored in UTC; the business zone (Europe/Paris) is applied by the domain.
 */
@Configuration
class ClockConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
