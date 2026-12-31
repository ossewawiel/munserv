package com.munserv.shared.config

import com.munserv.shared.ratelimit.AuthLimitProperties
import com.munserv.shared.ratelimit.AuthRateLimitFilter
import com.munserv.shared.security.AccountStatusFilter
import com.munserv.shared.security.JwtAuthenticationFilter
import com.munserv.support.api.SupportGrantActivityFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Lazy
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import tools.jackson.databind.ObjectMapper
import java.time.Clock

@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val jwtAuthenticationFilter: JwtAuthenticationFilter,
    @Lazy private val accountStatusFilter: AccountStatusFilter,
    @Lazy private val supportGrantActivityFilter: SupportGrantActivityFilter,
    private val unauthenticatedEntryPoint: UnauthenticatedEntryPoint,
    private val authLimitProperties: AuthLimitProperties,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {
    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .cors { }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .exceptionHandling { it.authenticationEntryPoint(unauthenticatedEntryPoint) }
            .authorizeHttpRequests { auth ->
                auth
                    // Public endpoints
                    .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                    .permitAll()
                    .requestMatchers("/error")
                    .permitAll()
                    // Public auth endpoints
                    .requestMatchers("/api/v1/auth/register")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/register/web")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/verify-otp")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/complete-registration")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/login")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/member/login")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/admin/login")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/refresh")
                    .permitAll()
                    .requestMatchers("/api/v1/auth/check-phone")
                    .permitAll()
                    // Protected auth endpoints (require authentication)
                    .requestMatchers("/api/v1/auth/change-password")
                    .authenticated()
                    .requestMatchers("/api/v1/auth/logout")
                    .authenticated()
                    // Sector settings are guarded by @RequireRole (SECTOR_CHIEF); require
                    // authentication here too so a missing/invalid token hits the entry
                    // point (401) before the role aspect can turn it into a 403.
                    .requestMatchers("/api/v1/sectors/*/settings", "/api/v1/sectors/*/settings/**")
                    .authenticated()
                    .requestMatchers(HttpMethod.GET, "/api/v1/sectors", "/api/v1/sectors/*")
                    .permitAll()
                    // A person reads the privacy notice before they have an account
                    .requestMatchers(HttpMethod.GET, "/api/v1/privacy-notice")
                    .permitAll()
                    .requestMatchers("/uploads/**")
                    .permitAll()
                    // Swagger/OpenAPI documentation endpoints
                    .requestMatchers("/swagger-ui.html", "/swagger-ui/**")
                    .permitAll()
                    .requestMatchers("/v3/api-docs/**", "/v3/api-docs.yaml")
                    .permitAll()
                    .requestMatchers("/swagger-resources/**", "/webjars/**")
                    .permitAll()
                    // Protected endpoints require authentication
                    // Only a member is about to report
                    .requestMatchers(HttpMethod.POST, "/api/v1/issues/suggestion")
                    .hasRole("MEMBER")
                    .requestMatchers("/api/v1/issues/**")
                    .authenticated()
                    .requestMatchers("/api/v1/members/**")
                    .authenticated()
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole("ADMIN")
                    // Bootstrap endpoints require super user role
                    .requestMatchers("/api/v1/bootstrap/**")
                    .hasRole("SUPER_USER")
                    // Support access endpoints require an authenticated admin (pod chief only, enforced by @RequireRole)
                    .requestMatchers("/api/v1/support-access/**")
                    .authenticated()
                    // Pod settings/dashboard/administrators and admin management are guarded by
                    // @RequireRole (POD_CHIEF / SECTOR_CHIEF); require authentication here too,
                    // so a missing/invalid token hits the entry point (401) before the role
                    // aspect's AccessDeniedException can be turned into a 403.
                    .requestMatchers("/api/v1/pod/**")
                    .authenticated()
                    .requestMatchers("/api/v1/admins/**")
                    .authenticated()
                    .anyRequest()
                    .authenticated()
            }.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(
                AuthRateLimitFilter(authLimitProperties, objectMapper, clock),
                JwtAuthenticationFilter::class.java,
            ).addFilterAfter(accountStatusFilter, JwtAuthenticationFilter::class.java)
            .addFilterAfter(supportGrantActivityFilter, JwtAuthenticationFilter::class.java)
            .build()
}
