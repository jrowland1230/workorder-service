package com.qts.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Application entry point for the work-order REST service. */
@SpringBootApplication
public class WorkOrderApplication {
    /** Starts the Spring Boot application. */
    public static void main(String[] args) { SpringApplication.run(WorkOrderApplication.class, args); }
}
