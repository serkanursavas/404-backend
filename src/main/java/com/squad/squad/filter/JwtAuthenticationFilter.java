package com.squad.squad.filter;

import com.squad.squad.security.CustomUserDetails;
import com.squad.squad.security.JwtUtils;
import com.squad.squad.service.impl.UserActivityService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtils jwtUtils;
    private final UserDetailsService customUserDetailsService;
    private final UserActivityService userActivityService;

    @Autowired
    public JwtAuthenticationFilter(@Lazy JwtUtils jwtUtils, @Lazy UserDetailsService customUserDetailsService,
                                   @Lazy UserActivityService userActivityService) {
        this.jwtUtils = jwtUtils;
        this.customUserDetailsService = customUserDetailsService;
        this.userActivityService = userActivityService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String authorizationHeader = request.getHeader("Authorization");

        String username = null;
        String token = null;

        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            token = authorizationHeader.substring(7);
            try {
                username = jwtUtils.extractUsername(token);
            } catch (Exception e) {
                // Malformed or invalid token — treat as unauthenticated, let Spring Security handle
            }
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = null;
            try {
                userDetails = customUserDetailsService.loadUserByUsername(username);
            } catch (UsernameNotFoundException e) {
                // Kullanıcı yok (ör. hesap silindi, kullanıcı adı anonimleşti): kimlik kurulmaz → 401 (500 değil)
            }

            if (userDetails != null && jwtUtils.validateToken(token, userDetails.getUsername())) {
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
                if (userDetails instanceof CustomUserDetails c) {
                    userActivityService.goruldur(c.getId(), request.getHeader("User-Agent"));
                }
            }
        }
        
        boolean isAuthenticated = SecurityContextHolder.getContext().getAuthentication() != null &&
                SecurityContextHolder.getContext().getAuthentication().isAuthenticated();

        String path = request.getRequestURI();

        if (isAuthenticated && (path.equals("/api/users/createUser") || path.equals("/api/users/login"))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Authenticated users cannot access this endpoint");
            return;
        }

        filterChain.doFilter(request, response);
    }
}