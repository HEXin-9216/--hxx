package com.example.enterprisedocumentstorageandsharingplatform.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SessionAuthenticationFilter sessionAuthenticationFilter() {
        return new SessionAuthenticationFilter();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .addFilterBefore(sessionAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/login", "/logout",
                    "/captcha",
                    "/css/**", "/js/**", "/images/**", "/assets/**", "/favicon.ico",
                    "/share/**",
                    "/api/shares/access",
                    "/api/shares/{shareToken}/download",
                    "/api/me",
                    "/error"
                ).permitAll()
                .requestMatchers("/admin/**").hasAuthority("ROLE_super_admin")
                .requestMatchers("/dept-admin/**").hasAuthority("ROLE_dept_admin")
                .requestMatchers("/employee/**").hasAuthority("ROLE_employee")
                .anyRequest().authenticated()
            )
            .headers(headers -> headers.frameOptions(frameOptions -> frameOptions.sameOrigin()));

        return http.build();
    }

    @Component
    public static class SessionAuthenticationFilter extends OncePerRequestFilter {

        private static final Set<String> PUBLIC_PATHS = new HashSet<>();

        static {
            PUBLIC_PATHS.add("/login");
            PUBLIC_PATHS.add("/logout");
            PUBLIC_PATHS.add("/captcha");
            PUBLIC_PATHS.add("/css/");
            PUBLIC_PATHS.add("/js/");
            PUBLIC_PATHS.add("/images/");
            PUBLIC_PATHS.add("/assets/");
            PUBLIC_PATHS.add("/favicon.ico");
            PUBLIC_PATHS.add("/share/");
            PUBLIC_PATHS.add("/api/me");
            PUBLIC_PATHS.add("/error");
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            String uri = request.getRequestURI();
            String contextPath = request.getContextPath();
            String path = uri.substring(contextPath.length());

            if (isPublicPath(path)) {
                filterChain.doFilter(request, response);
                return;
            }

            HttpSession session = request.getSession(false);
            if (session != null) {
                Object userId = session.getAttribute("userId");
                Object role = session.getAttribute("role");
                if (userId != null && role != null) {
                    String authority = "ROLE_" + role.toString().toLowerCase();
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            userId.toString(), null, List.of(new SimpleGrantedAuthority(authority)));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    filterChain.doFilter(request, response);
                    return;
                }
            }

            if ("XMLHttpRequest".equals(request.getHeader("X-Requested-With")) ||
                uri.startsWith(contextPath + "/api/")) {
                response.setContentType("application/json");
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.getWriter().write("{\"success\":false,\"message\":\"请先登录\"}");
            } else {
                response.sendRedirect("/login");
            }
        }

        private boolean isPublicPath(String path) {
            if (path == null || path.isEmpty()) return false;
            if (path.equals("/")) return true;
            for (String publicPath : PUBLIC_PATHS) {
                if (path.equals(publicPath) || path.startsWith(publicPath)) {
                    return true;
                }
            }
            return false;
        }
    }
}
