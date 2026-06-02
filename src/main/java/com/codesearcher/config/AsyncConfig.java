package com.codesearcher.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class AsyncConfig {

    private final AppProperties props;

    public AsyncConfig(AppProperties props) {
        this.props = props;
    }

    @Bean("taskExecutor")
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        int max = props.getTask().getMaxConcurrent();
        ex.setCorePoolSize(max);
        ex.setMaxPoolSize(max);
        ex.setQueueCapacity(100);
        ex.setThreadNamePrefix("cs-task-");
        ex.initialize();
        return ex;
    }
}
