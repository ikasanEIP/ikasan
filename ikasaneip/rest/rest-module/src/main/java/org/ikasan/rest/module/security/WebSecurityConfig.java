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
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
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
 *     <li>The CSRF token is kept in the {@value #CSRF_COOKIE} cookie, which the module's own pages can read, and
 *     is also written into the console's pages. Swagger UI sends it from the cookie, so a user logged in to the
 *     console can call the REST API from Swagger UI. {@link IkasanCsrfTokenRequestHandler} accepts both forms.</li>
 *     <li>{@link RestCrossSiteRequestFilter} rejects REST POSTs that could come from a
 *     cross-site HTML form using credentials the browser has cached.</li>
 * </ul>
 * Access to {@code /rest/**} is decided per endpoint with {@link IkasanRead}, {@link IkasanWrite} and {@link IkasanAdmin}.
 * <p>
 * The browser console is at the root of the module's context path: its pages ({@link #CONSOLE_PAGES}) need a
 * logged-in user; what each user may see and do is decided by the REST endpoints it calls. Its pages, login page and
 * assets get a strict Content Security Policy; the module's own pages keep {@link #DEFAULT_CONTENT_SECURITY_POLICY}.
 * Its login page, {@value #LOGIN_PAGE}, is the module's login page; a login goes to {@value #CONSOLE_HOME}, and a
 * failed login and a logout return to the login page.
 * <p>
 * The addresses of the JSP console that it replaced, {@value #OLD_HOME} and {@value #OLD_LOGIN_PAGE}, and the Flows
 * page's old address, {@value #OLD_FLOWS_PAGE}, are redirected to the console by the console itself; here they only
 * need the right access.
 */
@Configuration
@EnableWebSecurity
@EnableWebMvc
@EnableMethodSecurity
public class WebSecurityConfig {

    static final String REST_PATHS = "/rest/**";

    /**
     * The console's pages: the root, which redirects to {@value #CONSOLE_HOME}, and one address per page. They must
     * match {@code org.ikasan.web.console.ConsolePage.PAGES}; the browser tests check every page against this chain.
     */
    static final String[] CONSOLE_PAGES = { "/", "/flows", "/wiretap", "/errors", "/exclusions", "/system-events", "/scheduler" };

    static final String CONSOLE_HOME = "/flows";

    static final String LOGIN_PAGE = "/login";

    static final String CONSOLE_ASSETS = "/assets/**";

    static final String OLD_HOME = "/home.htm";

    static final String OLD_LOGIN_PAGE = "/login.jsp";

    /** The console's Flows page was at this address until Ikasan 5.2.1. The console redirects it to the Flows page. */
    static final String OLD_FLOWS_PAGE = "/modules";

    static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";

    /** Other responses, such as a module's own pages, may have inline styles, so only scripts are restricted. */
    static final String DEFAULT_CONTENT_SECURITY_POLICY = "script-src 'self'";

    /**
     * The console has no inline scripts or styles and loads nothing from other sites. Images may also be
     * {@code data:} URLs, which Bootstrap's stylesheet uses to draw check marks and arrows in form controls.
     */
    static final String CONSOLE_CONTENT_SECURITY_POLICY =
        "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; form-action 'self'; "
            + "frame-ancestors 'self'";

    static final String SESSION_COOKIE_SAME_SITE_PROPERTY = "server.servlet.session.cookie.same-site";

    /** The cookie that holds the CSRF token. Its name is the one Swagger UI reads by default. */
    static final String CSRF_COOKIE = "XSRF-TOKEN";

    /** The header that carries the CSRF token, as documented for REST clients that use the session. */
    static final String CSRF_HEADER = "X-CSRF-TOKEN";

    @Value("${ikasan.additional.unsecured.endpoint:}")
    private List<String> additionalUnsecuredEndpoints = new ArrayList<>();

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        additionalUnsecuredEndpoints.addAll(List.of(OLD_LOGIN_PAGE, REST_PATHS, "/actuator/**",
            LOGIN_PAGE, CONSOLE_ASSETS));
        RequestMatcher restRequestWithAuthorizationHeader = request ->
            request.getHeader("Authorization") != null && pathPattern(REST_PATHS).matches(request);
        RequestMatcher consolePaths = consolePaths();
        http
            .httpBasic(httpSecurityHttpBasicConfigurer -> {})
            .authorizeHttpRequests(authorizationManagerRequestMatcherRegistry
                -> authorizationManagerRequestMatcherRegistry
                    .requestMatchers(additionalUnsecuredEndpoints.toArray(new String[additionalUnsecuredEndpoints.size()]))
                    .permitAll()
                    .requestMatchers(CONSOLE_PAGES)
                    .authenticated()
                    .requestMatchers(OLD_HOME, OLD_FLOWS_PAGE)
                    .authenticated()
                    .requestMatchers("/admin/**")
                    .hasAnyAuthority("ALL", "WebServiceAdmin", "WriteBlueConsole")
                    .requestMatchers("/**")
                    .hasAnyAuthority("ALL", "ReadBlueConsole")
                    .anyRequest().authenticated())
            .formLogin(httpSecurityFormLoginConfigurer
                -> httpSecurityFormLoginConfigurer.loginPage(LOGIN_PAGE)
                .loginProcessingUrl("/j_spring_security_check")
                .usernameParameter("j_username")
                .passwordParameter("j_password")
                .defaultSuccessUrl(CONSOLE_HOME, true)
                .failureUrl(LOGIN_PAGE + "?error")
                .permitAll())
            .logout(httpSecurityLogoutConfigurer -> httpSecurityLogoutConfigurer
                .logoutSuccessUrl(LOGIN_PAGE + "?logout")
                .logoutUrl("/j_spring_security_logout")
                .deleteCookies("JSESSIONID"))
            .csrf(httpSecurityCsrfConfigurer
                -> httpSecurityCsrfConfigurer.ignoringRequestMatchers(restRequestWithAuthorizationHeader)
                    .csrfTokenRepository(csrfTokenRepository())
                    .csrfTokenRequestHandler(new IkasanCsrfTokenRequestHandler()))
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

    /**
     * Keeps the CSRF token in the {@value #CSRF_COOKIE} cookie. Scripts on the module's own pages, such as Swagger UI,
     * can read it; other sites cannot. The cookie is sent with {@code SameSite=Lax}, like the session cookie. The token
     * is sent back in the {@value #CSRF_HEADER} header.
     */
    static CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieName(CSRF_COOKIE);
        repository.setHeaderName(CSRF_HEADER);
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
        return repository;
    }

    /** The console's pages, login page and assets: the addresses that get the console's Content Security Policy. */
    static RequestMatcher consolePaths() {
        List<RequestMatcher> matchers = new ArrayList<>();
        for (String page : CONSOLE_PAGES) {
            matchers.add(pathPattern(page));
        }
        matchers.add(pathPattern(LOGIN_PAGE));
        matchers.add(pathPattern(CONSOLE_ASSETS));
        return new OrRequestMatcher(matchers);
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
