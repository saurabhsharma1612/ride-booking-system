package com.saurabh.ridebooking.configs;

import com.saurabh.ridebooking.configs.JwtService.AccessToken;
import com.saurabh.ridebooking.services.LoginSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    /** Request attribute with the id of the login that sent the request. */
    public static final String SESSION_ID = "loginSessionId";

    private final JwtService jwtService;
    private final LoginSessionService loginSessionService;
    private final UserDetailsService userDetailsService;

    public JwtAuthFilter(
            JwtService jwtService,
            LoginSessionService loginSessionService,
            UserDetailsService userDetailsService
    ) {
        this.jwtService = jwtService;
        this.loginSessionService = loginSessionService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<AccessToken> token = jwtService
                .readAccessToken(authHeader.substring(7))
                .filter(valid -> loginSessionService.isActive(valid.sessionId()));

        if (token.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        request.setAttribute(SESSION_ID, token.get().sessionId());

        if (SecurityContextHolder.getContext().getAuthentication() == null) {

            UserDetails userDetails =
                    userDetailsService.loadUserByUsername(token.get().email());

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    );

            authentication.setDetails(
                    new WebAuthenticationDetailsSource()
                            .buildDetails(request)
            );

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }
}