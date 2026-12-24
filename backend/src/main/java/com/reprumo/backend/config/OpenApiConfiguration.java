package com.reprumo.backend.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class OpenApiConfiguration {

	@Bean
	OpenAPI openApi(@Value("${app.openapi.server-url}") String serverUrl) {
		return new OpenAPI()
				.info(new Info().title("RepRumo API").version("1.0.0")
						.description("User registration API. Authentication and access tokens are not implemented yet."))
				.servers(List.of(new Server().url(serverUrl).description("Development API")));
	}
}
