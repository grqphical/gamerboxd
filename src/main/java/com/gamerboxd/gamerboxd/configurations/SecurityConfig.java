package com.gamerboxd.gamerboxd.configurations;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

@Configuration
public class SecurityConfig {
        private static final int REMEMBER_ME_SECONDS = 30 * 24 * 60 * 60;

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder(12);
        }

        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http, UserDetailsService userDetailsService,
                        PersistentTokenRepository tokenRepository,
                        GoogleLoginSuccessHandler googleLoginSuccessHandler) throws Exception {
                return http
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers("/error", "/signup").permitAll()
                                                .requestMatchers(HttpMethod.GET, "/js/**", "/css/**", "/images/**",
                                                                "/favicon.*", "/*.ico")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET, "/", "/feed", "/login", "/reviews", "/users/*",
                                                                "/users/*/followers", "/users/*/following",
                                                                "/auth/**", "/playlists", "/playlists/*")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/auth/**")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .formLogin(form -> form
                                                .loginPage("/login")
                                                .usernameParameter("email")
                                                .permitAll())
                                .oauth2Login(google -> google
                                                .loginPage("/login")
                                                .successHandler(googleLoginSuccessHandler)
                                                .failureUrl("/login?googleError"))
                                .rememberMe(rememberMe -> rememberMe
                                                .tokenRepository(tokenRepository)
                                                .userDetailsService(userDetailsService)
                                                .tokenValiditySeconds(REMEMBER_ME_SECONDS))
                                .logout(logout -> logout
                                                .deleteCookies("JSESSIONID")
                                                .permitAll())
                                .build();
        }
}
