package kz.onlinecourses.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * TODO (Zhanibek): correlation-id filter, CORS for one front-end origin, aggregated Swagger UI.
 * TODO (Edige): filter that rejects requests without a valid JWT before routing.
 */
@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
