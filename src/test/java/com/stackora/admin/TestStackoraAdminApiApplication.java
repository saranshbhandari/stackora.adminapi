package com.stackora.admin;

import org.springframework.boot.SpringApplication;

import de.bwaldvogel.mongo.MongoServer;
import de.bwaldvogel.mongo.backend.memory.MemoryBackend;

/**
 * Runs the API against an in-memory Mongo server, no database install needed: {@code ./mvnw spring-boot:test-run}.
 * Data is lost on restart.
 */
public class TestStackoraAdminApiApplication {

    public static void main(String[] args) {
        MongoServer server = new MongoServer(new MemoryBackend());
        String uri = server.bindAndGetConnectionString() + "/stackora_admin";
        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown));
        SpringApplication.from(StackoraAdminApiApplication::main)
                .withAdditionalProfiles("inmemory")
                .run(append(args, "--spring.mongodb.uri=" + uri));
    }

    private static String[] append(String[] args, String extra) {
        String[] result = java.util.Arrays.copyOf(args, args.length + 1);
        result[args.length] = extra;
        return result;
    }
}
