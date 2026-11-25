package com.shopkart.api.service;

import com.shopkart.api.dto.auth.AuthResponse;
import com.shopkart.api.dto.auth.LoginRequest;
import com.shopkart.api.dto.auth.RegisterRequest;
import com.shopkart.api.entity.AppUser;
import com.shopkart.api.entity.Role;
import com.shopkart.api.exception.ConflictException;
import com.shopkart.api.repository.UserRepository;
import com.shopkart.api.security.JwtService;
import com.shopkart.api.util.SecurityUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Login and self-registration. New users always get the USER role. */
@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager, UserRepository userRepository,
                       UserDetailsService userDetailsService, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Checks the username and password with Spring Security and returns a JWT.
     *
     * @throws org.springframework.security.authentication.BadCredentialsException on wrong credentials
     *         (mapped to 401 by GlobalExceptionHandler)
     */
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        UserDetails user = (UserDetails) authentication.getPrincipal();
        return toResponse(user);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("Username '%s' is already taken".formatted(request.username()));
        }
        userRepository.save(new AppUser(request.username(), passwordEncoder.encode(request.password()), Role.USER));
        return toResponse(userDetailsService.loadUserByUsername(request.username()));
    }

    private AuthResponse toResponse(UserDetails user) {
        return new AuthResponse(
                jwtService.generateToken(user),
                TOKEN_TYPE,
                jwtService.getExpirationSeconds(),
                user.getUsername(),
                SecurityUtils.primaryRole(user));
    }
}
