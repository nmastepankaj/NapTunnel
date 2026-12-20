package com.codingnap.naptunnel.server;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(TunnelProperties.class)
public class TunnelServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TunnelServerApplication.class, args);
    }
}
