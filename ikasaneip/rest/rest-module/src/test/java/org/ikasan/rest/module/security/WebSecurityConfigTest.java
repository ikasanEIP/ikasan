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

import jakarta.servlet.http.Cookie;
import org.ikasan.security.service.authentication.IkasanAuthentication;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.test.web.support.WebTestUtils;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Checks the module's security filter chain for the two kinds of client:
 * machine clients using HTTP Basic, and browsers using the login session.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { WebSecurityConfig.class, WebSecurityConfigTest.TestConfig.class })
@TestPropertySource(properties = "ikasan.additional.unsecured.endpoint=/public/**,/status")
public class WebSecurityConfigTest
{
    private static final String USER = "admin";
    private static final String PASSWORD = "secret";
    /** A user with no console authority. */
    private static final String OTHER_USER = "other";
    private static final String REST = "/rest/securityTest";
    private static final String JSON = "{\"name\":\"value\"}";

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @Before
    public void setup()
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
        // csrf() replaces the filter's token repository for the whole context; start each test with the module's own
        WebTestUtils.setCsrfTokenRepository(new MockHttpServletRequest(webApplicationContext.getServletContext()),
            WebSecurityConfig.csrfTokenRepository());
    }

    // ---- machine clients: HTTP Basic, no CSRF token ----

    @Test
    public void basic_get_is_allowed() throws Exception
    {
        mockMvc.perform(get(REST).with(httpBasic(USER, PASSWORD))).andExpect(status().isOk());
    }

    @Test
    public void basic_state_changes_do_not_need_csrf_token() throws Exception
    {
        mockMvc.perform(post(REST).with(httpBasic(USER, PASSWORD))
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(post(REST).with(httpBasic(USER, PASSWORD))).andExpect(status().isOk());
        mockMvc.perform(put(REST).with(httpBasic(USER, PASSWORD))
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(delete(REST).with(httpBasic(USER, PASSWORD))).andExpect(status().isOk());
    }

    @Test
    public void basic_request_does_not_create_session() throws Exception
    {
        MvcResult result = mockMvc.perform(get(REST).with(httpBasic(USER, PASSWORD)))
            .andExpect(status().isOk()).andReturn();
        assertNull(result.getRequest().getSession(false));
        assertNull("machine clients do not get the CSRF cookie", result.getResponse().getCookie(WebSecurityConfig.CSRF_COOKIE));
    }

    @Test
    public void basic_wrong_password_is_challenged() throws Exception
    {
        mockMvc.perform(get(REST).with(httpBasic(USER, "wrong")))
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }

    @Test
    public void rest_post_with_form_content_type_is_rejected() throws Exception
    {
        // what a cross-site HTML form could send, with Basic credentials cached by the browser
        for (MediaType formType : List.of(MediaType.APPLICATION_FORM_URLENCODED, MediaType.MULTIPART_FORM_DATA, MediaType.TEXT_PLAIN))
        {
            mockMvc.perform(post(REST).with(httpBasic(USER, PASSWORD)).contentType(formType).content("a=b"))
                .andExpect(status().isUnsupportedMediaType());
        }
    }

    // ---- browsers: login session ----

    @Test
    public void login_without_csrf_token_is_refused() throws Exception
    {
        mockMvc.perform(post("/j_spring_security_check").param("j_username", USER).param("j_password", PASSWORD))
            .andExpect(status().isForbidden());
    }

    @Test
    public void login_does_not_keep_password_in_session() throws Exception
    {
        MockHttpSession session = login();
        SecurityContext context = (SecurityContext) session
            .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertTrue(context.getAuthentication() instanceof IkasanAuthentication);
        assertEquals(USER, context.getAuthentication().getName());
        assertNull(context.getAuthentication().getCredentials());
    }

    @Test
    public void session_get_is_allowed() throws Exception
    {
        mockMvc.perform(get(REST).session(login())).andExpect(status().isOk());
    }

    @Test
    public void session_state_changes_need_csrf_token() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post(REST).session(session).contentType(MediaType.APPLICATION_JSON).content(JSON))
            .andExpect(status().isForbidden());
        mockMvc.perform(put(REST).session(session).contentType(MediaType.APPLICATION_JSON).content(JSON))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete(REST).session(session)).andExpect(status().isForbidden());
    }

    @Test
    public void session_state_changes_with_csrf_header_are_allowed() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post(REST).session(session).with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(put(REST).session(session).with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(delete(REST).session(session).with(csrf().asHeader())).andExpect(status().isOk());
    }

    // ---- Swagger UI: login session, CSRF token from the XSRF-TOKEN cookie ----

    @Test
    public void csrf_token_cookie_is_readable_by_the_modules_pages() throws Exception
    {
        Cookie cookie = csrfCookie(mockMvc.perform(get("/status")).andReturn());
        assertNotNull("the XSRF-TOKEN cookie is written", cookie);
        assertFalse("scripts on the module's pages can read it", cookie.isHttpOnly());
        assertFalse(cookie.getValue().isBlank());
        assertEquals("Lax", cookie.getAttribute("SameSite"));
    }

    @Test
    public void session_state_changes_with_token_from_cookie_are_allowed() throws Exception
    {
        // what Swagger UI sends: the session cookie, the XSRF-TOKEN cookie and the same token in X-CSRF-TOKEN
        SwaggerUiLogin login = loginWithCookieToken();
        mockMvc.perform(post(REST).session(login.session).cookie(login.cookie).header(WebSecurityConfig.CSRF_HEADER, login.cookie.getValue())
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(put(REST).session(login.session).cookie(login.cookie).header(WebSecurityConfig.CSRF_HEADER, login.cookie.getValue())
            .contentType(MediaType.APPLICATION_JSON).content(JSON)).andExpect(status().isOk());
        mockMvc.perform(delete(REST).session(login.session).cookie(login.cookie).header(WebSecurityConfig.CSRF_HEADER, login.cookie.getValue()))
            .andExpect(status().isOk());
    }

    @Test
    public void session_state_changes_with_wrong_or_unmatched_token_are_refused() throws Exception
    {
        SwaggerUiLogin login = loginWithCookieToken();
        // no token
        mockMvc.perform(delete(REST).session(login.session).cookie(login.cookie)).andExpect(status().isForbidden());
        // a header that does not match the cookie
        mockMvc.perform(delete(REST).session(login.session).cookie(login.cookie).header(WebSecurityConfig.CSRF_HEADER, "wrong"))
            .andExpect(status().isForbidden());
        // a token without the cookie it came from
        mockMvc.perform(delete(REST).session(login.session).header(WebSecurityConfig.CSRF_HEADER, login.cookie.getValue()))
            .andExpect(status().isForbidden());
    }

    private record SwaggerUiLogin(MockHttpSession session, Cookie cookie) {}

    /**
     * Logs in as a browser does, with the token from the XSRF-TOKEN cookie, and returns the session and the cookie
     * written after the login, which holds a new token.
     */
    private SwaggerUiLogin loginWithCookieToken() throws Exception
    {
        Cookie before = csrfCookie(mockMvc.perform(get("/status")).andReturn());
        MvcResult result = mockMvc.perform(post("/j_spring_security_check").cookie(before)
                .param("j_username", USER).param("j_password", PASSWORD).param("_csrf", before.getValue()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/flows"))
            .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        Cookie after = csrfCookie(mockMvc.perform(get(REST).session(session)).andExpect(status().isOk()).andReturn());
        assertNotEquals("the login changes the token", before.getValue(), after.getValue());
        return new SwaggerUiLogin(session, after);
    }

    private static Cookie csrfCookie(MvcResult result)
    {
        Cookie cookie = result.getResponse().getCookie(WebSecurityConfig.CSRF_COOKIE);
        assertNotNull("the response writes the XSRF-TOKEN cookie", cookie);
        return cookie;
    }

    @Test
    public void session_post_to_other_pages_needs_csrf_token() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post("/modules/securityTest").session(session)).andExpect(status().isForbidden());
        mockMvc.perform(post("/modules/securityTest").session(session).with(csrf())).andExpect(status().isOk());
    }

    @Test
    public void anonymous_console_request_to_rest_is_not_challenged() throws Exception
    {
        // no WWW-Authenticate header, so the browser does not show a Basic prompt and cache what is typed
        mockMvc.perform(get(REST).header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
    }

    @Test
    public void anonymous_machine_request_to_rest_is_challenged() throws Exception
    {
        mockMvc.perform(get(REST))
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE));
    }

    @Test
    public void anonymous_browser_page_request_is_sent_to_console_login() throws Exception
    {
        for (String page : List.of("/", "/home.htm", "/modules", "/status/other"))
        {
            mockMvc.perform(get(page).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    public void old_login_page_address_does_not_need_login() throws Exception
    {
        // the console redirects it to /login
        mockMvc.perform(get("/login.jsp")).andExpect(status().isOk());
    }

    @Test
    public void login_changes_session_id() throws Exception
    {
        // a session id known before login, for example one planted by an attacker, must not become the logged-in session
        MockHttpSession session = new MockHttpSession();
        String idBeforeLogin = session.getId();
        MvcResult result = mockMvc.perform(post("/j_spring_security_check").session(session)
                .param("j_username", USER).param("j_password", PASSWORD).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andReturn();
        assertNotEquals(idBeforeLogin, result.getRequest().getSession(false).getId());
    }

    @Test
    public void logout_without_csrf_token_is_refused() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post("/j_spring_security_logout").session(session)).andExpect(status().isForbidden());
        assertFalse(session.isInvalid());
        mockMvc.perform(get(REST).session(session)).andExpect(status().isOk());
    }

    @Test
    public void logout_ends_session() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post("/j_spring_security_logout").session(session).with(csrf()).accept(MediaType.TEXT_HTML))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?logout"))
            .andExpect(cookie().maxAge("JSESSIONID", 0));
        assertTrue(session.isInvalid());
    }

    @Test
    public void console_logout_with_fetch_ends_session_without_redirect() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post("/j_spring_security_logout").session(session).with(csrf().asHeader())
                .header("X-Requested-With", "XMLHttpRequest"))
            .andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
    }

    // ---- ikasan.additional.unsecured.endpoint ----

    @Test
    public void additional_unsecured_endpoints_do_not_need_login() throws Exception
    {
        mockMvc.perform(get("/public/securityTest")).andExpect(status().isOk());
        mockMvc.perform(get("/status")).andExpect(status().isOk());
    }

    @Test
    public void paths_not_listed_as_unsecured_still_need_login() throws Exception
    {
        mockMvc.perform(get("/status/other").accept(MediaType.TEXT_HTML))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }

    // ---- the browser console, at the root ----

    @Test
    public void anonymous_console_page_request_is_sent_to_console_login() throws Exception
    {
        for (String page : WebSecurityConfig.CONSOLE_PAGES)
        {
            mockMvc.perform(get(page).accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    public void console_login_page_and_assets_do_not_need_login() throws Exception
    {
        mockMvc.perform(get("/login")).andExpect(status().isOk());
        mockMvc.perform(get("/assets/js/app.js")).andExpect(status().isOk());
    }

    @Test
    public void console_pages_need_a_login_but_no_console_authority() throws Exception
    {
        // what the user may see is decided by the REST endpoints the page calls
        MockHttpSession session = login(OTHER_USER);
        for (String page : WebSecurityConfig.CONSOLE_PAGES)
        {
            mockMvc.perform(get(page).session(session)).andExpect(status().isOk());
        }
        // the old console address and the Flows page's old address only redirect to the console
        mockMvc.perform(get("/home.htm").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/modules").session(session)).andExpect(status().isOk());
        // the module's other pages, at the root too, still need a console authority
        mockMvc.perform(get("/modules/other").session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get("/status/other").session(session)).andExpect(status().isForbidden());
    }

    @Test
    public void failed_login_returns_to_console_login() throws Exception
    {
        mockMvc.perform(post("/j_spring_security_check")
                .param("j_username", USER).param("j_password", "wrong").with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    public void console_pages_get_a_strict_content_security_policy() throws Exception
    {
        MockHttpSession session = login();
        List<String> paths = new ArrayList<>(List.of(WebSecurityConfig.CONSOLE_PAGES));
        paths.addAll(List.of("/login", "/assets/js/app.js"));
        for (String path : paths)
        {
            mockMvc.perform(get(path).session(session))
                .andExpect(header().string("Content-Security-Policy",
                    "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; form-action 'self'; "
                        + "frame-ancestors 'self'"));
        }
    }

    @Test
    public void other_pages_keep_the_script_only_content_security_policy() throws Exception
    {
        mockMvc.perform(get("/public/securityTest"))
            .andExpect(header().string("Content-Security-Policy", "script-src 'self'"));
        // the module's own pages next to the console's, at the root or below a console page's address
        MockHttpSession session = login();
        for (String path : List.of("/home.htm", "/modules/other", "/status/other"))
        {
            mockMvc.perform(get(path).session(session))
                .andExpect(header().string("Content-Security-Policy", "script-src 'self'"));
        }
    }

    /** Logs in and checks that the login goes to the console. */
    private MockHttpSession login(String user) throws Exception
    {
        MvcResult result = mockMvc.perform(post("/j_spring_security_check")
                .param("j_username", user).param("j_password", PASSWORD).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/flows"))
            .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private MockHttpSession login() throws Exception
    {
        return login(USER);
    }

    @TestConfiguration
    static class TestConfig
    {
        /** Authenticates like the module's provider: returns an IkasanAuthentication that holds the password. */
        @Bean
        public AuthenticationProvider testAuthenticationProvider()
        {
            return new AuthenticationProvider()
            {
                @Override
                public Authentication authenticate(Authentication authentication)
                {
                    String name = authentication.getName();
                    if (!(USER.equals(name) || OTHER_USER.equals(name)) || !PASSWORD.equals(authentication.getCredentials()))
                    {
                        throw new BadCredentialsException("bad credentials");
                    }
                    String authority = USER.equals(name) ? "ALL" : "SomeOtherAuthority";
                    return new IkasanAuthentication(true, () -> name, List.of(new SimpleGrantedAuthority(authority)),
                        (String) authentication.getCredentials(), 0L);
                }

                @Override
                public boolean supports(Class<?> authentication)
                {
                    return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
                }
            };
        }

        @Bean
        public TestRestController testRestController()
        {
            return new TestRestController();
        }

        @Bean
        public TestConsoleController testConsoleController()
        {
            return new TestConsoleController();
        }
    }

    @RestController
    @RequestMapping(REST)
    static class TestRestController
    {
        @GetMapping
        @PreAuthorize("hasAnyAuthority('ALL','WebServiceAdmin')")
        public String get() { return "ok"; }

        @PostMapping
        @PreAuthorize("hasAnyAuthority('ALL','WebServiceAdmin')")
        public String post() { return "ok"; }

        @PutMapping
        @PreAuthorize("hasAnyAuthority('ALL','WebServiceAdmin')")
        public String put() { return "ok"; }

        @DeleteMapping
        @PreAuthorize("hasAnyAuthority('ALL','WebServiceAdmin')")
        public String delete() { return "ok"; }
    }

    @Controller
    static class TestConsoleController
    {
        @PostMapping("/modules/securityTest")
        @ResponseBody
        public String post() { return "ok"; }

        @GetMapping({ "/public/securityTest", "/status", "/status/other", "/", "/home.htm", "/login.jsp",
            "/flows", "/modules", "/wiretap", "/errors", "/exclusions", "/system-events", "/scheduler", "/modules/other", "/login", "/assets/js/app.js" })
        @ResponseBody
        public String get() { return "ok"; }
    }
}
