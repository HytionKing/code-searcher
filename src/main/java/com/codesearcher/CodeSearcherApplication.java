package com.codesearcher;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@MapperScan("com.codesearcher.mapper")
public class CodeSearcherApplication {
    public static void main(String[] args) {
        ensureDir("./data");
        ensureDir("./logs");
        ensureDir("./workspace");
        ensureDir("./build-logs");
        SpringApplication.run(CodeSearcherApplication.class, args);
    }

    private static void ensureDir(String path) {
        java.io.File f = new java.io.File(path);
        if (!f.exists()) f.mkdirs();
    }
}
