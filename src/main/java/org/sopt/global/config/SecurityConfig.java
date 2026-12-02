package org.sopt.global.config;

import org.sopt.domain.auth.repository.AccessTokenBlacklistRepository;
import org.sopt.domain.auth.repository.SessionBlacklistRepository;
import org.sopt.domain.member.repository.MemberRepository;
import org.sopt.global.security.authentication.CustomAccessDeniedHandler;
import org.sopt.global.security.authentication.JwtAuthenticationEntryPoint;
import org.sopt.global.security.authentication.JwtAuthenticationFilter;
import org.sopt.global.security.jwt.JwtProvider;
import org.sopt.global.security.oauth.handler.OAuthLoginSuccessHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtProvider jwtProvider;

    public SecurityConfig(JwtProvider jwtProvider) {
        this.jwtProvider = jwtProvider;
    }

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            MemberRepository memberRepository,
            AccessTokenBlacklistRepository accessTokenBlacklistRepository,
            OAuthLoginSuccessHandler oAuthLoginSuccessHandler,
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            CustomAccessDeniedHandler customAccessDeniedHandler,
            SessionBlacklistRepository sessionBlacklistRepository
    ) {
        CookieCsrfTokenRepository csrfRepository = new CookieCsrfTokenRepository();

        csrfRepository.setCookieCustomizer(cookie -> cookie
                .secure(true)
                .sameSite("Strict"));

        return http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .ignoringRequestMatchers("/api/**")
                )
                // 폼 로그인, HTTP Basic 비활성화
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .oauth2Login(oauth -> oauth
                        .successHandler(oAuthLoginSuccessHandler)
                        .failureHandler((request, response, exception) -> {
                            SecurityContextHolder.clearContext();

                            var session = request.getSession(false);
                            if (session != null) {
                                session.invalidate();
                            }

                            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                        }))
                // 세션 STATELESS
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // URL별 접근 권한 설정
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/auth/**",
                                "/oauth2/authorization/**",
                                "/login/oauth2/code/**"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/members")
                        .hasAuthority("ROLE_ADMIN")
                        .anyRequest().authenticated())
                // 인증 실패 시 401 응답
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler)
                )
                // JWT 인증 필터 추가
                .addFilterBefore(new JwtAuthenticationFilter(
                                jwtProvider,
                                memberRepository,
                                accessTokenBlacklistRepository,
                                sessionBlacklistRepository
                        ),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
