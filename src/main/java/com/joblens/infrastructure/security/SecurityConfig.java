package com.joblens.infrastructure.security;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.infrastructure.web.OpenApiController;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String WEBJARS_PATH = "/webjars/**";

    private final AccessTokenAuthenticator accessTokenAuthenticator;
    private final SecurityErrorHandler securityErrorHandler;
    private final CorsConfigurationSource corsConfigurationSource;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   @Value("${app.api.base-path}") String apiBasePath,
                                                   @Value("${app.openapi.enabled}") boolean openApiEnabled) {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(apiBasePath + "/auth/**", "/error").permitAll();
                    if (openApiEnabled) {
                        auth.requestMatchers(OpenApiController.SPEC_PATH, OpenApiController.UI_PATH, WEBJARS_PATH)
                                .permitAll();
                    } else {
                        // Spring Boot serves webjars by default; without this an authenticated user could fetch them.
                        auth.requestMatchers(WEBJARS_PATH).denyAll();
                    }
                    auth.anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .addFilterBefore(new JwtAuthenticationFilter(accessTokenAuthenticator),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
