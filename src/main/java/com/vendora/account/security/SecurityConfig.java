package com.vendora.account.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final CorsConfigurationSource corsConfigurationSource;
    private final AiRateLimitFilter aiRateLimitFilter;
    private final AuthRateLimitFilter authRateLimitFilter;
    private final CustomOAuth2UserService customOAuth2UserService;
    private final OAuth2AuthenticationSuccessHandler oAuth2SuccessHandler;
    private final OAuth2AuthenticationFailureHandler oAuth2FailureHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> res.sendError(HttpServletResponse.SC_UNAUTHORIZED))
                )
                .authorizeHttpRequests(auth -> auth

                        // The end of a live (SSE) connection comes through here again without its user; it was checked when it opened.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()

                        // auth (the mobile handoff creator needs a signed-in session; it must stay above the permitAll)
                        .requestMatchers("/api/auth/mobile/web-handoff").authenticated()
                        .requestMatchers("/api/auth/**").permitAll()
                        // Spring forwards unhandled exceptions here; if it needs auth, every 500 turns into an empty 401.
                        .requestMatchers("/error").permitAll()

                        // oauth2
                        .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()

                        // categories
                        .requestMatchers(HttpMethod.GET, "/api/categories/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/categories/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/categories/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/categories/**").hasRole("ADMIN")

                        // stores
                        .requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()

                        // products
                        .requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()

                        // user
                        .requestMatchers(HttpMethod.DELETE, "/api/users/**").hasRole("ADMIN")

                        // static resources
                        .requestMatchers("/logo.png", "/instagram.png").permitAll()
                        .requestMatchers("/uploads/**").permitAll()

                        // swagger
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()

                        // stores (reads are public; writes keep their method-level rules)
                        .requestMatchers(HttpMethod.GET, "/api/stores/my-stores").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/stores", "/api/stores/*").permitAll()

                        // product reviews (list is public)
                        .requestMatchers(HttpMethod.GET, "/api/reviews/product/**").permitAll()

                        // shipment tracking by number (slim DTO, public)
                        .requestMatchers(HttpMethod.GET, "/api/shipments/track/*").permitAll()

                        // product questions (list is public)
                        .requestMatchers(HttpMethod.GET, "/api/questions/product/**").permitAll()

                        // payment
                        .requestMatchers("/api/payments/webhook").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/iyzico/webhook", "/api/payments/iyzico/callback").permitAll()

                        // refunds
                        .requestMatchers("/api/refunds/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/refunds/store/**").hasRole("CORPORATE")
                        .requestMatchers("/api/refunds/**").hasAnyRole("INDIVIDUAL", "CORPORATE", "ADMIN")

                        // wishlists
                        .requestMatchers("/api/wishlists/**").hasRole("INDIVIDUAL")

                        // coupons
                        .requestMatchers(HttpMethod.GET, "/api/coupons/my-store").hasRole("CORPORATE")
                        .requestMatchers(HttpMethod.POST, "/api/coupons").hasRole("CORPORATE")
                        .requestMatchers(HttpMethod.POST, "/api/coupons/apply").hasRole("INDIVIDUAL")
                        .requestMatchers(HttpMethod.DELETE, "/api/coupons/remove").hasRole("INDIVIDUAL")
                        .requestMatchers(HttpMethod.DELETE, "/api/coupons/**").hasAnyRole("CORPORATE", "ADMIN")

                        // store reviews (GET public, POST individual)
                        .requestMatchers(HttpMethod.GET, "/api/store-reviews/store/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/store-reviews").hasRole("INDIVIDUAL")
                        .requestMatchers(HttpMethod.GET, "/api/store-reviews/my").hasRole("INDIVIDUAL")

                        .anyRequest().authenticated()
                )
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2Login(oauth2 -> oauth2
                        .userInfoEndpoint(info -> info.userService(customOAuth2UserService))
                        .successHandler(oAuth2SuccessHandler)
                        .failureHandler(oAuth2FailureHandler)
                )
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(authRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(aiRateLimitFilter, JwtAuthFilter.class)
                .build();
    }
}
