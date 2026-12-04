package com.joblens.support;

import com.joblens.infrastructure.config.ClockConfig;
import com.joblens.infrastructure.exception.ErrorResponseFactory;
import com.joblens.infrastructure.security.CorsConfig;
import com.joblens.infrastructure.security.SecurityConfig;
import com.joblens.infrastructure.security.SecurityErrorHandler;
import org.springframework.context.annotation.Import;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Real security rules and error handling for a @WebMvcTest slice. The test still names its controller
 * and mocks AccessTokenAuthenticator itself.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({SecurityConfig.class, CorsConfig.class, SecurityErrorHandler.class, ErrorResponseFactory.class,
        ClockConfig.class})
public @interface ImportWebSecurity {
}
