/*
 * $Id$
 * $URL$
 *
 * ====================================================================
 * Ikasan Enterprise Integration Platform
 *
 * Distributed under the Modified BSD License.
 * Copyright notice: The copyright for this software and a full listing
 * of individual contributors are as shown in the packaged copyright.txt
 * file.
 *
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *  - Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 *
 *  - Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 *  - Neither the name of the ORGANIZATION nor the names of its contributors may
 *    be used to endorse or promote products derived from this software without
 *    specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE
 * USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * ====================================================================
 */
package org.ikasan.rest.module.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.server.servlet.CookieSameSiteSupplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.ArrayList;
import java.util.List;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

/**
 * The module's security filter chain, shared by the REST API and the web console.
 * <ul>
 *     <li>Users log in with the login form and are then identified by their HTTP session.</li>
 *     <li>Machine clients, such as the Dashboard, use HTTP Basic on every request.</li>
 *     <li>Requests that change state and are authenticated by the session need a CSRF token.
 *     REST requests that carry an {@code Authorization} header are exempt, because a browser
 *     cannot add that header to a cross-site request.</li>
 *     <li>{@link RestCrossSiteRequestFilter} rejects REST POSTs that could come from a
 *     cross-site HTML form using credentials the browser has cached.</li>
 * </ul>
 * Access to {@code /rest/**} is decided per endpoint with {@link IkasanRead}, {@link IkasanWrite} and {@link IkasanAdmin}.
 * <p>
 * The browser console under {@value #CONSOLE_PATHS} needs a logged-in user; what each user may see and do is
 * decided by the REST endpoints it calls. Its pages get a stricter Content Security Policy than the old JSP console.
 * The console's login form sends the {@value #CONSOLE_LOGIN_PARAMETER} parameter, so that a login from it, or a
 * failed one, returns to the console rather than to the old JSP pages.
 */
@Configuration
@EnableWebSecurity
@EnableWebMvc
@EnableMethodSecurity
public class WebSecurityConfig {

    static final String REST_PATHS = "/rest/**";

    static final String CONSOLE_PATHS = "/console/**";

    static final String CONSOLE_LOGIN_PAGE = "/console/login";

    static final String CONSOLE_LOGIN_PARAMETER = "ikasan-console";

    static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";

    /** The old JSP console has inline styles, so only scripts are restricted. */
    static final String DEFAULT_CONTENT_SECURITY_POLICY = "script-src 'self'";

    /**
     * The console has no inline scripts or styles and loads nothing from other sites. Images may also be
     * {@code data:} URLs, which Bootstrap's stylesheet uses to draw check marks and arrows in form controls.
     */
    static final String CONSOLE_CONTENT_SECURITY_POLICY =
        "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; form-action 'self'; "
            + "frame-ancestors 'self'";

    static final String SESSION_COOKIE_SAME_SITE_PROPERTY = "server.servlet.session.cookie.same-site";

    @Value("${ikasan.additional.unsecured.endpoint:}")
    private List<String> additionalUnsecuredEndpoints = new ArrayList<>();

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        additionalUnsecuredEndpoints.addAll(List.of("/login.jsp", "/css/**", "/images/**", "/js/**", REST_PATHS, "/actuator/**",
            CONSOLE_LOGIN_PAGE, "/console/assets/**"));
        RequestMatcher restRequestWithAuthorizationHeader = request ->
            request.getHeader("Authorization") != null && pathPattern(REST_PATHS).matches(request);
        RequestMatcher consolePaths = pathPattern(CONSOLE_PATHS);
        http
            .httpBasic(httpSecurityHttpBasicConfigurer -> {})
            .authorizeHttpRequests(authorizationManagerRequestMatcherRegistry
                -> authorizationManagerRequestMatcherRegistry
                    .requestMatchers(additionalUnsecuredEndpoints.toArray(new String[additionalUnsecuredEndpoints.size()]))
                    .permitAll()
                    .requestMatchers(CONSOLE_PATHS)
                    .authenticated()
                    .requestMatchers("/admin/**")
                    .hasAnyAuthority("ALL", "WebServiceAdmin", "WriteBlueConsole")
                    .requestMatchers("/**")
                    .hasAnyAuthority("ALL", "ReadBlueConsole")
                    .anyRequest().authenticated())
            .formLogin(httpSecurityFormLoginConfigurer
                -> httpSecurityFormLoginConfigurer.loginPage("/login.jsp")
                .loginProcessingUrl("/j_spring_security_check")
                .usernameParameter("j_username")
                .passwordParameter("j_password")
                .successHandler(loginSuccessHandler())
                .failureHandler(loginFailureHandler())
                .permitAll())
            .exceptionHandling(exceptionHandlingConfigurer -> exceptionHandlingConfigurer
                .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint(CONSOLE_LOGIN_PAGE), consolePaths))
            .logout(httpSecurityLogoutConfigurer -> httpSecurityLogoutConfigurer
                .logoutSuccessUrl("/")
                .logoutUrl("/j_spring_security_logout")
                .deleteCookies("JSESSIONID"))
            .csrf(httpSecurityCsrfConfigurer
                -> httpSecurityCsrfConfigurer.ignoringRequestMatchers(restRequestWithAuthorizationHeader))
            .addFilterBefore(new RestCrossSiteRequestFilter(pathPattern(REST_PATHS)), CsrfFilter.class)
            .headers(httpSecurityHeadersConfigurer
                -> {httpSecurityHeadersConfigurer.frameOptions(frameOptionsConfig
                    -> frameOptionsConfig.sameOrigin());
                    httpSecurityHeadersConfigurer.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(consolePaths,
                        new StaticHeadersWriter(CONTENT_SECURITY_POLICY, CONSOLE_CONTENT_SECURITY_POLICY)));
                    httpSecurityHeadersConfigurer.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        new NegatedRequestMatcher(consolePaths),
                        new StaticHeadersWriter(CONTENT_SECURITY_POLICY, DEFAULT_CONTENT_SECURITY_POLICY)));
            });

        return http.build();
    }

    private static boolean isConsoleLogin(HttpServletRequest request)
    {
        return request.getParameter(CONSOLE_LOGIN_PARAMETER) != null;
    }

    private static AuthenticationSuccessHandler loginSuccessHandler()
    {
        SimpleUrlAuthenticationSuccessHandler jspConsole = new SimpleUrlAuthenticationSuccessHandler("/home.htm");
        jspConsole.setAlwaysUseDefaultTargetUrl(true);
        SimpleUrlAuthenticationSuccessHandler console = new SimpleUrlAuthenticationSuccessHandler("/console/");
        console.setAlwaysUseDefaultTargetUrl(true);
        return (request, response, authentication) -> (isConsoleLogin(request) ? console : jspConsole)
            .onAuthenticationSuccess(request, response, authentication);
    }

    private static AuthenticationFailureHandler loginFailureHandler()
    {
        AuthenticationFailureHandler jspConsole = new SimpleUrlAuthenticationFailureHandler("/login.jsp?error");
        AuthenticationFailureHandler console = new SimpleUrlAuthenticationFailureHandler(CONSOLE_LOGIN_PAGE + "?error");
        return (request, response, exception) -> (isConsoleLogin(request) ? console : jspConsole)
            .onAuthenticationFailure(request, response, exception);
    }

    /**
     * Sends the session cookie with {@code SameSite=Lax}, so browsers do not send it with cross-site POSTs.
     * A module that sets {@value #SESSION_COOKIE_SAME_SITE_PROPERTY} keeps its own setting.
     */
    @Bean
    public CookieSameSiteSupplier ikasanSessionCookieSameSiteSupplier(Environment environment) {
        if (environment.containsProperty(SESSION_COOKIE_SAME_SITE_PROPERTY)) {
            return cookie -> null;
        }
        return CookieSameSiteSupplier.ofLax().whenHasName("JSESSIONID");
    }
}
