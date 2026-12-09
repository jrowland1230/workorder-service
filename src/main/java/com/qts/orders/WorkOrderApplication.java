package com.qts.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** Application entry point for the work-order REST service. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class WorkOrderApplication {
    /** Starts the Spring Boot application. */
    public static void main(String[] args) { SpringApplication.run(WorkOrderApplication.class, args); }
}
