package ca.hccis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OsrsApplication {

	public static void main(String[] args) {
		System.out.println(">>> STARTING MY OSRS APPLICATION <<<");

		SpringApplication.run(OsrsApplication.class, args);
	}

}
