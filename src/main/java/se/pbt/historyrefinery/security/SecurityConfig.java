package se.pbt.historyrefinery.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Duration;
import java.util.List;

/**
 * Keeps the database open for reading and closed for writing. Anyone may read, also from web
 * pages on other sites; creating, replacing and deleting require the admin account through HTTP
 * Basic authentication.
 *
 * <p>Only active when the application serves HTTP. Data commands run without a web server, so
 * they need no admin password.
 */
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(AdminProperties.class)
public class SecurityConfig {

    /**
     * Defines which requests need authentication and how failures are answered.
     *
     * <p>CSRF protection is off because the API keeps no session and uses no cookies: every write
     * carries its own credentials, so another site cannot make a browser send them unknowingly.
     *
     * @param http              Spring Security's builder for the filter chain
     * @param exceptionResolver resolves errors the same way as in controllers, so a failed login
     *                          is answered with Problem Details like every other error
     * @return the security filter chain
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        AuthenticationEntryPoint problemDetails =
                (request, response, exception) -> exceptionResolver.resolveException(request, response, null, exception);

        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                        .anyRequest().authenticated())
                .cors(Customizer.withDefaults())
                .httpBasic(basic -> basic.authenticationEntryPoint(problemDetails))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(problemDetails))
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * Lets web pages on any site read the API from the browser, so browser clients such as
     * Conspectus can be served from their own address. The data is open to everyone anyway.
     *
     * <p>Browsers may only read: writes from another site are refused, since they would have to
     * carry the admin's password in a page anyone can open. The {@code ETag} header is made
     * readable, and {@code If-None-Match} may be sent, so browser clients can ask for 304 Not
     * Modified like any other client.
     *
     * @return the rules for requests from other sites
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration reading = new CorsConfiguration();
        reading.setAllowedOrigins(List.of(CorsConfiguration.ALL));
        reading.setAllowedMethods(List.of(HttpMethod.GET.name(), HttpMethod.HEAD.name()));
        reading.setAllowedHeaders(List.of(HttpHeaders.ACCEPT, HttpHeaders.IF_NONE_MATCH));
        reading.setExposedHeaders(List.of(HttpHeaders.ETAG));
        reading.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", reading);
        return source;
    }

    /**
     * Provides the single admin account. The password is hashed at startup, so the plain text is
     * never kept in the user store.
     *
     * @param admin           the configured username and password
     * @param passwordEncoder hashes the password
     * @return the user store with the admin account
     */
    @Bean
    UserDetailsService userDetailsService(AdminProperties admin, PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(User.withUsername(admin.username())
                .password(passwordEncoder.encode(admin.password()))
                .roles("ADMIN")
                .build());
    }

    /**
     * Hashes passwords with BCrypt, prefixed with the algorithm name so it can be changed later
     * without invalidating existing hashes.
     *
     * @return the password encoder
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
