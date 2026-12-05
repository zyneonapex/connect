package com.zyneonstudios.apex.connect.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the Apex Connect server.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ApexConnectServer {

    /**
     * Creates the application class. Only used by Spring.
     */
    public ApexConnectServer() {
    }

    /**
     * Starts the server.
     *
     * @param args command line arguments that are passed on to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(ApexConnectServer.class, args);
    }
}
