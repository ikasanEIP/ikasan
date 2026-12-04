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

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.UUID;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;

/**
 * The System events page. Each test records events with its own subject, because the module is shared.
 */
public class SystemEventsPageTest
{
    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private String marker;

    @Before
    public void setUp()
    {
        marker = "ui" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Page open(TestUser user, String query)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("console/system-events" + query));
        waitUntilLoaded(page);
        return page;
    }

    private static void waitUntilLoaded(Page page)
    {
        page.waitForSelector("#page-body[data-loaded=true]");
    }

    private static Locator results(Page page)
    {
        return page.locator("#results tbody tr");
    }

    private static void submitSearch(Page page)
    {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Search").setExact(true)).click();
        page.waitForURL("**/console/system-events?**");
        waitUntilLoaded(page);
    }

    @Test
    public void read_console_user_finds_events_by_subject()
    {
        browser.module().logSystemEvent(marker, "First action", "tester");
        browser.module().logSystemEvent(marker, "Second action", "tester");

        Page page = open(VIEWER, "");
        page.getByLabel("Subject").fill(marker);
        submitSearch(page);
        assertThat(results(page)).hasCount(2);
        // both were recorded in the same second, so their order is not fixed
        assertThat(page.locator("#results tbody")).containsText("First action");
        assertThat(page.locator("#results tbody")).containsText("Second action");
        assertThat(results(page).first()).containsText("tester");
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 2 of 2");
        assertThat(page.getByLabel("Subject")).hasValue(marker);
    }

    @Test
    public void search_by_action_user_and_time()
    {
        browser.module().logSystemEvent(marker, "Action " + marker, "tester-" + marker);
        Page page = open(VIEWER, "?action=" + encode("Action " + marker));
        assertThat(results(page)).hasCount(1);

        page.getByLabel("User").fill("tester-" + marker);
        submitSearch(page);
        assertThat(results(page)).hasCount(1);

        page.getByLabel("User").fill("someone-else");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No system events match the search.");

        page.getByLabel("User").fill("");
        page.getByLabel("From").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No system events match the search.");

        page.getByLabel("From").fill("2000-01-01T00:00:00");
        page.getByLabel("Until").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
    }

    @Test
    public void results_are_shown_a_page_at_a_time()
    {
        for (int i = 1; i <= 23; i++)
        {
            browser.module().logSystemEvent(marker, "Action " + i, "tester");
        }
        Page page = open(VIEWER, "?subject=" + marker);
        assertThat(results(page)).hasCount(20);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 20 of 23");
        page.locator(".pager a[rel=next]").click();
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(3);
        assertThat(page.locator(".pager-summary")).hasText("Showing 21 to 23 of 23");
    }

    @Test
    public void a_change_made_in_the_console_is_recorded_with_the_user()
    {
        Page page = browser.login(OPERATOR);
        page.navigate(browser.module().url("console/modules?flow=" + encode(FLOW_NAME) + "&element=" + encode("Dev Null Producer")));
        waitUntilLoaded(page);
        page.onDialog(dialog -> dialog.accept());
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Add wiretap before")).click();
        assertThat(page.locator("#flash-banner")).hasText("Wiretap before Dev Null Producer created.");
        waitUntilLoaded(page);
        page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName("Wiretap triggers"))
            .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(java.util.regex.Pattern.compile("^Delete")))
            .first().click();
        assertThat(page.locator("#flash-banner")).hasText("Trigger deleted.");
        waitUntilLoaded(page);

        page.navigate(browser.module().url("console/system-events?actor=operator&action=" + encode("Delete Wiretap")));
        waitUntilLoaded(page);
        assertThat(results(page).first()).containsText("Delete Wiretap");
        assertThat(results(page).first()).containsText("Dev Null Producer");
        assertThat(results(page).first()).containsText("operator");
    }

    private static String encode(String value)
    {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }
}
