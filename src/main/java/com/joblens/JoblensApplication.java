package com.joblens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JoblensApplication {

	public static void main(String[] args) {
		// The JDBC driver sends the JVM zone to Postgres, which rejects legacy IDs like America/Buenos_Aires.
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
		SpringApplication.run(JoblensApplication.class, args);
	}

}
