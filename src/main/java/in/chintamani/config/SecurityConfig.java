package in.chintamani.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security is here only for CSRF protection (requirements section 10): every POST must carry
 * the token that Thymeleaf puts into each form. There is no login in Phase 1 (Q-01), so every page is
 * open to whoever can reach the application.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll());
        // A rejected token almost always means the session ended while a page was left open. The
        // operator then needs the same "upload expired" message as for any other expired session.
        http.exceptionHandling(handling -> handling.accessDeniedHandler((request, response, denied) ->
                response.sendRedirect(request.getContextPath() + "/billing/upload?expired")));
        return http.build();
    }

    /** Without this bean Spring Boot creates a user with a generated password and logs it. */
    @Bean
    UserDetailsService noUsers() {
        return new InMemoryUserDetailsManager();
    }
}
