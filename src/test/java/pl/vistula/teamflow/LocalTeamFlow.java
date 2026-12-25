package pl.vistula.teamflow;

import org.springframework.boot.SpringApplication;

/** Run this class in IntelliJ (or "mvn spring-boot:test-run") to start the app without installing PostgreSQL. */
public class LocalTeamFlow {

    public static void main(String[] args) {
        SpringApplication.from(TeamFlowApplication::main).with(EmbeddedDatabaseConfig.class).run(args);
    }
}
