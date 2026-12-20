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
package org.ikasan.web.console;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.Assert.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Checks the console's server-rendered page shells. The browser behaviour is tested in the
 * {@code ikasan-webconsole-ui-tests} module.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@WebAppConfiguration
@ContextConfiguration(classes = { ConsoleConfiguration.class, ConsoleControllerTest.WebConfig.class })
public class ConsoleControllerTest
{
    private static final CsrfToken CSRF = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "test-token");

    /** A script element with no src, or any style attribute or element: the console's CSP would block them. */
    private static final Pattern INLINE_SCRIPT_OR_STYLE =
        Pattern.compile("<script(?![^>]*\\bsrc=)[^>]*>|\\sstyle=|<style", Pattern.CASE_INSENSITIVE);

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ThymeleafViewResolver ikasanConsoleViewResolver;

    private MockMvc mockMvc;

    @Configuration
    @EnableWebMvc
    static class WebConfig { }

    @Before
    public void setup()
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    private MockHttpServletRequestBuilder page(String path)
    {
        return get(path).contextPath("/my-module").requestAttr(CsrfToken.class.getName(), CSRF);
    }

    private String render(String path) throws Exception
    {
        return mockMvc.perform(page("/my-module" + path))
            .andExpect(status().isOk())
            .andExpect(content().contentType("text/html;charset=UTF-8"))
            .andReturn().getResponse().getContentAsString();
    }

    @Test
    public void login_page_posts_to_the_login_url()
    {
        String html = renderUnchecked("/login");
        assertTrue(html, html.contains("action=\"/my-module/j_spring_security_check\""));
        assertTrue(html, html.contains("name=\"_csrf\" value=\"test-token\""));
        assertTrue(html, html.contains("name=\"j_username\""));
        assertTrue(html, html.contains("name=\"j_password\""));
    }

    @Test
    public void pages_carry_context_path_and_csrf_token_for_the_scripts()
    {
        String html = renderUnchecked("/flows");
        assertTrue(html, html.contains("<meta name=\"ikasan-context-path\" content=\"/my-module/\">"));
        assertTrue(html, html.contains("<meta name=\"_csrf\" content=\"test-token\">"));
        assertTrue(html, html.contains("<meta name=\"_csrf_header\" content=\"X-CSRF-TOKEN\">"));
        assertTrue(html, html.contains("<script type=\"module\" src=\"/my-module/assets/js/app.js\"></script>"));
    }

    @Test
    public void navigation_lists_every_page_hidden_until_the_user_is_known()
    {
        String html = renderUnchecked("/flows");
        for (ConsolePage page : ConsolePage.PAGES)
        {
            assertTrue(html, html.contains("href=\"/my-module/" + page.id() + "\""));
        }
        // the pages and the REST API link
        assertEquals(ConsolePage.PAGES.size() + 1, html.split("data-level=\"read\"", -1).length - 1);
    }

    @Test
    public void navigation_ends_with_a_link_to_the_rest_api_documentation()
    {
        String html = renderUnchecked("/flows");
        int scheduler = html.indexOf(">Scheduler</a>");
        int restApi = html.indexOf(">REST API</a>");
        assertTrue(html, scheduler > 0 && restApi > scheduler);
        assertTrue(html, Pattern.compile("<a id=\"api-docs-link\" class=\"nav-link\"\\s+href=\"/my-module/swagger-ui.html\" "
            + "target=\"_blank\" rel=\"noopener\" data-level=\"read\" hidden>REST API</a>").matcher(html).find());
    }

    @Test
    public void rest_api_link_follows_the_springdoc_settings()
    {
        MockEnvironment environment = new MockEnvironment();
        assertEquals("/swagger-ui.html", ConsoleConfiguration.apiDocumentationPath(environment));
        environment.setProperty("springdoc.swagger-ui.path", "/api-docs.html");
        assertEquals("/api-docs.html", ConsoleConfiguration.apiDocumentationPath(environment));
        environment.setProperty("springdoc.swagger-ui.enabled", "false");
        assertNull(ConsoleConfiguration.apiDocumentationPath(environment));
    }

    @Test
    public void page_mapping_names_every_page_and_nothing_else()
    {
        String ids = ConsolePage.PAGES.stream().map(ConsolePage::id).collect(Collectors.joining("|"));
        assertEquals("/{pageId:" + ids + "}", ConsolePage.PATHS);
    }

    @Test
    public void page_is_marked_current_in_the_navigation() throws Exception
    {
        String html = render("/wiretap");
        assertTrue(html, html.contains(">Wiretap events</h1>"));
        assertTrue(html, Pattern.compile("href=\"/my-module/wiretap\"[^>]*aria-current=\"page\"").matcher(html).find());
    }

    @Test
    public void every_page_runs_its_own_script()
    {
        for (ConsolePage page : ConsolePage.PAGES)
        {
            String html = renderUnchecked("/" + page.id());
            assertTrue(html, html.contains("<div id=\"page-body\""));
            assertTrue(html, html.contains("<script type=\"module\" src=\"/my-module/assets/js/pages/" + page.id()
                + ".js\"></script>"));
        }
    }

    @Test
    public void unknown_page_is_not_found() throws Exception
    {
        mockMvc.perform(page("/my-module/nothing-here")).andExpect(status().isNotFound());
        mockMvc.perform(page("/my-module/console/")).andExpect(status().isNotFound());
        mockMvc.perform(page("/my-module/modules/other")).andExpect(status().isNotFound());
    }

    @Test
    public void root_opens_the_flows_page() throws Exception
    {
        mockMvc.perform(page("/my-module/")).andExpect(redirectedUrl("/my-module/flows"));
    }

    @Test
    public void old_modules_page_address_opens_the_flows_page_with_the_same_query() throws Exception
    {
        mockMvc.perform(page("/my-module/modules")).andExpect(redirectedUrl("/my-module/flows"));
        mockMvc.perform(page("/my-module/modules?flow=Order+Flow&element=File+Consumer"))
            .andExpect(redirectedUrl("/my-module/flows?flow=Order+Flow&element=File+Consumer"));
    }

    @Test
    public void pages_have_no_inline_scripts_or_styles()
    {
        for (String path : new String[] { "/login", "/flows", "/wiretap" })
        {
            String html = renderUnchecked(path);
            assertFalse(path + ":\n" + html, INLINE_SCRIPT_OR_STYLE.matcher(html).find());
        }
    }

    @Test
    public void console_view_resolver_leaves_the_module_its_own_views() throws Exception
    {
        assertNull(ikasanConsoleViewResolver.resolveViewName("home", Locale.ENGLISH));
        assertNull(ikasanConsoleViewResolver.resolveViewName("modules/modules", Locale.ENGLISH));
        assertNotNull(ikasanConsoleViewResolver.resolveViewName("console/page", Locale.ENGLISH));
    }

    @Test
    public void old_console_addresses_redirect_to_the_console() throws Exception
    {
        mockMvc.perform(get("/home.htm")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/flows"));
        mockMvc.perform(get("/login.jsp")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/modules/viewModule.htm")).andExpect(status().isNotFound());
    }

    @Test
    public void assets_are_served() throws Exception
    {
        for (String asset : new String[] { "js/app.js", "js/api.js", "js/roles.js", "js/user.js", "js/dom.js",
            "js/configuration.js", "js/actions.js", "js/search.js", "js/payload.js", "js/pages/flows.js", "js/pages/wiretap.js", "js/pages/errors.js", "js/pages/exclusions.js",
            "js/pages/system-events.js", "js/pages/scheduler.js", "css/console.css", "img/ikasan.svg" })
        {
            mockMvc.perform(get("/assets/" + asset)).andExpect(status().isOk());
        }
    }

    @Test
    public void bootstrap_is_served_from_its_webjar() throws Exception
    {
        for (String asset : List.of("css/bootstrap.min.css", "js/bootstrap.bundle.min.js"))
        {
            mockMvc.perform(get("/assets/vendor/bootstrap/" + asset)).andExpect(status().isOk());
        }
    }

    private String renderUnchecked(String path)
    {
        try
        {
            return render(path);
        }
        catch (Exception e)
        {
            throw new AssertionError(e);
        }
    }
}
