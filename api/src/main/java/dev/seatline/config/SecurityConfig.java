package dev.seatline.config;

import dev.seatline.common.endpoints.Endpoints;


import io.swagger.v3.oas.models.*;
import io.swagger.v3.oas.models.security.*;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
class SecurityConfig {
    @Bean SecurityFilterChain filter(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET,Endpoints.SHOWS + "/**","/swagger-ui/**",
                    "/swagger-ui.html","/v3/api-docs/**","/actuator/health").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(withDefaults())).build();
    }

    @Bean OpenAPI contract(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) {
        var flow = new OAuthFlow().authorizationUrl(issuer+"/protocol/openid-connect/auth")
            .tokenUrl(issuer+"/protocol/openid-connect/token").scopes(new Scopes().addString("openid","Identify customer"));
        var scheme = new SecurityScheme().type(SecurityScheme.Type.OAUTH2)
            .flows(new OAuthFlows().authorizationCode(flow));
        return new OpenAPI()
            .servers(List.of(new Server().url("/")))
            .components(new Components().addSecuritySchemes("customer",scheme));
    }
}
