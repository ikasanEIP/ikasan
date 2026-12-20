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
package org.ikasan.web.console.ui;

import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.RequestOptions;
import org.ikasan.web.console.ConsolePage;
import org.junit.Rule;
import org.junit.Test;

import java.util.List;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;
import static org.junit.Assert.*;

/**
 * The console shell: login, logout, navigation per role, and the protections the shell relies on.
 */
public class ConsoleShellTest
{
    /** The console's pages, then the link to the REST API's Swagger UI page. */
    private static final List<String> ALL_PAGES =
        List.of("Flows", "Wiretap events", "Errors", "Exclusions", "System events", "Scheduler", "REST API");

    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private Locator visibleNavigation(Page page)
    {
        return page.locator(".console-nav a:visible");
    }

    // ---- login and logout ----

    @Test
    public void anonymous_user_is_sent_to_the_login_page()
    {
        for (String address : List.of("", "flows", "modules", "wiretap", "errors", "exclusions", "system-events", "scheduler"))
        {
            Page page = browser.open(address);
            assertTrue(address + " -> " + page.url(), page.url().endsWith(CONTEXT_PATH + "/login"));
        }
        Page page = browser.page();
        assertThat(page).hasTitle("Log in · " + MODULE_NAME + " · Ikasan");
    }

    @Test
    public void old_console_addresses_lead_to_the_console()
    {
        for (String oldAddress : List.of("", "home.htm", "login.jsp"))
        {
            Page page = browser.open(oldAddress);
            assertTrue(oldAddress + " -> " + page.url(), page.url().endsWith(CONTEXT_PATH + "/login"));
        }

        browser.login(VIEWER);
        for (String oldAddress : List.of("", "home.htm"))
        {
            Page page = browser.open(oldAddress);
            assertTrue(oldAddress + " -> " + page.url(), page.url().endsWith(CONTEXT_PATH + "/flows"));
        }
    }

    @Test
    public void old_modules_page_address_opens_the_same_flow_or_component_on_the_flows_page()
    {
        browser.login(VIEWER);
        Page page = browser.open("modules?flow=Scheduled+Flow&element=Dev+Null+Producer");
        assertTrue(page.url(), page.url().endsWith(CONTEXT_PATH + "/flows?flow=Scheduled+Flow&element=Dev+Null+Producer"));
        assertThat(page.locator(".console-nav a[aria-current=page]")).hasText("Flows");
    }

    @Test
    public void other_old_console_pages_are_gone()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        browser.login(ADMIN);
        Response response = browser.page().navigate(browser.module().url("modules/viewModule.htm"));
        assertEquals(404, response.status());
    }

    @Test
    public void user_logs_in_to_the_flows_page_and_sees_name_and_module()
    {
        Page page = browser.login(ADMIN);
        assertTrue(page.url(), page.url().endsWith(CONTEXT_PATH + "/flows"));
        assertThat(page.locator("#user-name")).hasText("admin");
        assertThat(page.locator(".brand .module-name")).hasText(MODULE_NAME);
        assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Flows").setLevel(1))).isVisible();
        assertThat(page.locator(".console-nav a[aria-current=page]")).hasText("Flows");
    }

    @Test
    public void rest_api_link_opens_swagger_ui_in_a_new_tab()
    {
        Page page = browser.login(VIEWER);
        Page swagger = page.context().waitForPage(() ->
            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("REST API")).click());
        swagger.waitForLoadState();
        assertTrue(swagger.url(), swagger.url().contains(CONTEXT_PATH + "/swagger-ui/"));
        assertThat(swagger.locator(".swagger-ui").first()).isVisible();
        assertThat(page.locator(".console-nav a[aria-current=page]")).hasText("Flows");
    }

    @Test
    public void wrong_password_shows_an_error_on_the_login_page()
    {
        Page page = browser.login(ADMIN.username(), "wrong");
        assertTrue(page.url(), page.url().endsWith(CONTEXT_PATH + "/login?error"));
        assertThat(page.locator("#login-error")).isVisible();
    }

    @Test
    public void logout_ends_the_session()
    {
        Page page = browser.login(VIEWER);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log out")).click();
        page.waitForURL("**/login?logout");
        assertThat(page.locator("#logged-out")).isVisible();

        browser.open("flows");
        assertTrue(page.url(), page.url().endsWith(CONTEXT_PATH + "/login"));
    }

    @Test
    public void ended_session_sends_the_console_back_to_login()
    {
        browser.expectConsoleError(error -> error.contains("401"));
        Page page = browser.login(VIEWER);
        browser.context().clearCookies();
        page.evaluate("async () => { const api = await import('./assets/js/api.js'); "
            + "try { await api.get('rest/user/current'); } catch (e) { } }");
        page.waitForURL("**/login");
    }

    // ---- navigation per role ----

    @Test
    public void admin_sees_every_page_and_no_read_only_badge()
    {
        Page page = browser.login(ADMIN);
        assertThat(visibleNavigation(page)).hasText(ALL_PAGES.toArray(String[]::new));
        assertThat(page.locator("#read-only-badge")).isHidden();
    }

    @Test
    public void write_console_user_sees_every_page_and_no_read_only_badge()
    {
        Page page = browser.login(OPERATOR);
        assertThat(visibleNavigation(page)).hasText(ALL_PAGES.toArray(String[]::new));
        assertThat(page.locator("#read-only-badge")).isHidden();
    }

    @Test
    public void read_console_user_sees_every_page_marked_read_only()
    {
        Page page = browser.login(VIEWER);
        assertThat(visibleNavigation(page)).hasText(ALL_PAGES.toArray(String[]::new));
        assertThat(page.locator("#read-only-badge")).isVisible();
    }

    @Test
    public void user_without_console_authority_sees_no_pages()
    {
        browser.expectConsoleError(error -> error.contains("403"));
        Page page = browser.login(OUTSIDER);
        assertThat(visibleNavigation(page)).hasCount(0);
        assertThat(page.locator("#no-access")).isVisible();
        assertThat(page.locator("main .content")).isHidden();
    }

    @Test
    public void navigation_opens_a_page_and_marks_it_current()
    {
        Page page = browser.login(VIEWER);
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Scheduler")).click();
        page.waitForURL("**/scheduler");
        assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Scheduler"))).isVisible();
        assertThat(page.locator(".console-nav a[aria-current=page]")).hasText("Scheduler");
    }

    // ---- protections ----

    @Test
    public void console_pages_have_a_strict_content_security_policy()
    {
        String strict = "default-src 'self'; img-src 'self' data:; object-src 'none'; base-uri 'self'; "
            + "form-action 'self'; frame-ancestors 'self'";
        Response response = browser.page().navigate(browser.module().url("login"));
        assertEquals(strict, response.headerValue("content-security-policy"));

        // every page the console has, so the security chain's list of console pages cannot fall behind
        browser.login(VIEWER);
        for (ConsolePage consolePage : ConsolePage.PAGES)
        {
            response = browser.page().navigate(browser.module().url(consolePage.id()));
            assertEquals(consolePage.id(), 200, response.status());
            assertEquals(consolePage.id(), strict, response.headerValue("content-security-policy"));
        }
    }

    @Test
    public void the_modules_own_pages_keep_the_script_only_content_security_policy()
    {
        browser.login(VIEWER);
        Response response = browser.page().navigate(browser.module().url("swagger-ui/index.html"));
        assertEquals(200, response.status());
        assertEquals("script-src 'self'", response.headerValue("content-security-policy"));
    }

    @Test
    public void state_change_without_csrf_token_is_refused()
    {
        browser.expectConsoleError(error -> error.contains("403"));
        Page page = browser.login(OPERATOR);
        Object status = page.evaluate("async () => (await fetch('rest/scheduler/standby', { method: 'POST', "
            + "headers: { 'X-Requested-With': 'XMLHttpRequest' } })).status");
        assertEquals(403, ((Number) status).intValue());
    }

    @Test
    public void state_change_through_the_console_api_sends_the_csrf_token()
    {
        Page page = browser.login(OPERATOR);
        page.evaluate("async () => { const api = await import('./assets/js/api.js'); "
            + "await api.post('rest/scheduler/standby'); await api.post('rest/scheduler/resume'); }");
    }

    @Test
    public void console_call_without_session_gets_401_without_a_login_prompt()
    {
        APIResponse response = browser.context().request().get(browser.module().url("rest/user/current"),
            RequestOptions.create().setHeader("X-Requested-With", "XMLHttpRequest"));
        assertEquals(401, response.status());
        assertNull(response.headers().get("www-authenticate"));
    }
}
