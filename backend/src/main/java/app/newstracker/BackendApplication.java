package app.newstracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import app.newstracker.security.PasswordHashTool;

@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) throws Exception {
		if (args.length > 0 && PasswordHashTool.COMMAND.equals(args[0])) {
			PasswordHashTool.run();
			return;
		}
		SpringApplication.run(BackendApplication.class, args);
	}

}
