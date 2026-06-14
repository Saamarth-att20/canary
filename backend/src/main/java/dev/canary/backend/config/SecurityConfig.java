package dev.canary.backend.config;

import dev.canary.backend.auth.JwtAuthFilter;
import dev.canary.backend.security.AgentApiKeyFilter;
import dev.canary.backend.security.ScopeEnforcementFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Application security policy.
 *
 * Route rules (when auth is enforced):
 *   - /api/v1/auth/**      public  (login, signup)
 *   - /api/v1/webhooks/**  public  (authenticated by per-source HMAC, not JWT)
 *   - /api/v1/health,/ready public
 *   - everything else      requires a valid JWT
 *
 * The {@code local} (in-memory) profile is an auth-free quick-demo mode — there's
 * no user table there. Real auth requires the {@code postgres} profile. This keeps
 * the easy local demo working while the sellable path is fully authenticated.
 *
 * Stateless: no server-side sessions; every request carries its own token.
 *
 * @author Saamarth Attray
 */
@Configuration
public class SecurityConfig {

    private final JwtAuthFilter          jwtAuthFilter;
    private final AgentApiKeyFilter      agentApiKeyFilter;
    private final ScopeEnforcementFilter scopeEnforcementFilter;
    private final boolean authEnforced;
    private final org.springframework.beans.factory.ObjectProvider<dev.canary.backend.auth.LocalDemoPrincipalFilter> localDemoFilter;

    public SecurityConfig(
        JwtAuthFilter jwtAuthFilter,
        AgentApiKeyFilter agentApiKeyFilter,
        ScopeEnforcementFilter scopeEnforcementFilter,
        Environment env,
        org.springframework.beans.factory.ObjectProvider<dev.canary.backend.auth.LocalDemoPrincipalFilter> localDemoFilter
    ) {
        this.jwtAuthFilter          = jwtAuthFilter;
        this.agentApiKeyFilter      = agentApiKeyFilter;
        this.scopeEnforcementFilter = scopeEnforcementFilter;
        this.localDemoFilter        = localDemoFilter;
        this.authEnforced           = !Arrays.asList(env.getActiveProfiles()).contains("local");
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        if (authEnforced) {
            http
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/api/v1/auth/login", "/api/v1/auth/signup", "/api/v1/auth/refresh").permitAll()
                    .requestMatchers("/api/v1/webhooks/**").permitAll()
                    .requestMatchers("/api/v1/billing/webhook").permitAll()
                    .requestMatchers("/api/v1/health", "/api/v1/ready", "/api/v1/config").permitAll()
                    .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                    .requestMatchers("/v1/**").authenticated()
                    .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(agentApiKeyFilter, JwtAuthFilter.class)
                .addFilterAfter(scopeEnforcementFilter, AgentApiKeyFilter.class);
        } else {
            // Local demo mode: everything open. Inject a demo principal so the
            // controllers (which read tenant from the principal) work without login.
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            var demo = localDemoFilter.getIfAvailable();
            if (demo != null) {
                http.addFilterBefore(demo, UsernamePasswordAuthenticationFilter.class);
            }
        }

        return http.build();
    }

    @Bean
    @Primary
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecureRandom secureRandom() {
        return new SecureRandom();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration cfg) throws Exception {
        return cfg.getAuthenticationManager();
    }
}
