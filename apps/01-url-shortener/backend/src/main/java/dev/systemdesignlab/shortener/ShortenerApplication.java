package dev.systemdesignlab.shortener;

import java.time.Clock;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@OpenAPIDefinition(
        info = @Info(title = "Linksmith URL Shortener API", version = "1.0",
                description = "System Design Lab: short links, custom aliases, expiry and redirection. Local development demo."),
        servers = @Server(url = "/", description = "Current origin"))
@SpringBootApplication
public class ShortenerApplication {
    public static void main(String[] args) {
        SpringApplication.run(ShortenerApplication.class, args);
    }

    @Bean Clock clock() { return Clock.systemUTC(); }
}
