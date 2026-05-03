package com.heartsimulator;

import com.heartsimulator.model.HeartState;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SimulatorConfig {

    @Bean
    public HeartState heartState() {
        return new HeartState();
    }
}
