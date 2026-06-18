package com.example.hellorag;

import com.example.hellorag.config.ApplicationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(ApplicationProperties.class)
public class HelloRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(HelloRagApplication.class, args);
    }
}

