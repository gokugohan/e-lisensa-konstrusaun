package tl.elisensa.shared;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

    /** All legal dates are reckoned in Timor-Leste time. Tests replace this bean with a fixed clock. */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Dili"));
    }
}
