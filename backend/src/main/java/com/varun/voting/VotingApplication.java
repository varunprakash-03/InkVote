package com.varun.voting;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VotingApplication {

    public static void main(String[] args) {
        // The JDBC driver sends the JVM's zone name to PostgreSQL, which rejects old names that Windows
        // still uses, such as Asia/Calcutta.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(VotingApplication.class, args);
    }
}
