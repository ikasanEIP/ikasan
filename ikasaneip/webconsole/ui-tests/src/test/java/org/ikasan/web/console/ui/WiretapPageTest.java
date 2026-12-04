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
import static org.junit.Assert.*;

/**
 * The Wiretap events page: search, paging, one event and its payload. The events are stored directly through the
 * wiretap service; each test uses its own marker in event ids and payloads, because the module is shared.
 */
public class WiretapPageTest
{
    private static final String PRODUCER = "Dev Null Producer";

    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private String marker;

    @Before
    public void setUp()
    {
        marker = "ui" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Page search(TestUser user, String query)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("console/wiretap" + query));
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

    private static Locator section(Page page, String name)
    {
        return page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private static Locator button(Page page, String name)
    {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private void submitSearch(Page page)
    {
        button(page, "Search").click();
        page.waitForURL("**/console/wiretap?**");
        waitUntilLoaded(page);
    }

    @Test
    public void read_console_user_finds_events_by_payload_and_reads_one()
    {
        browser.module().tapEvent(PRODUCER, marker + "-1", "<order><id>1</id><note>" + marker + "</note></order>");
        browser.module().tapEvent(PRODUCER, marker + "-2", "<order><id>2</id><note>" + marker + "</note></order>");

        Page page = search(VIEWER, "");
        page.getByLabel("Payload contains").fill(marker);
        submitSearch(page);
        assertThat(results(page)).hasCount(2);
        assertThat(results(page).first()).containsText(marker + "-2");
        assertThat(results(page).first()).containsText(PRODUCER);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 2 of 2");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        Locator event = section(page, "Wiretap event");
        assertThat(event).containsText(FLOW_NAME);
        assertThat(event).containsText(marker + "-2");
        assertThat(page.locator("#payload")).hasText("<order>\n  <id>2</id>\n  <note>" + marker + "</note>\n</order>");

        button(page, "Show as stored").click();
        assertThat(page.locator("#payload")).hasText("<order><id>2</id><note>" + marker + "</note></order>");
        assertThat(button(page, "Show indented XML")).isVisible();
    }

    @Test
    public void search_is_kept_when_returning_from_an_event()
    {
        browser.module().tapEvent(PRODUCER, marker, "{\"id\":1}");
        Page page = search(VIEWER, "");
        page.getByLabel("Event id").fill(marker);
        submitSearch(page);
        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);

        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Search results")).click();
        waitUntilLoaded(page);
        assertThat(page.getByLabel("Event id")).hasValue(marker);
        assertThat(results(page)).hasCount(1);

        page.goBack();
        waitUntilLoaded(page);
        assertThat(section(page, "Wiretap event")).containsText(marker);
    }

    @Test
    public void json_payload_is_indented()
    {
        browser.module().tapEvent(PRODUCER, marker, "{\"order\":{\"id\":7,\"lines\":[1,2]}}");
        Page page = search(VIEWER, "?eventId=" + marker);
        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(page.locator("#payload")).hasText("{\n  \"order\": {\n    \"id\": 7,\n    \"lines\": [\n      1,\n      2\n    ]\n  }\n}");
    }

    @Test
    public void payload_markup_is_shown_as_text()
    {
        String payload = "<img src=x onerror=\"document.body.dataset.hacked='yes'\"><script>document.body.dataset.hacked='yes'</script>";
        browser.module().tapEvent(PRODUCER, marker, payload);
        Page page = search(VIEWER, "?eventId=" + marker);
        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(page.locator("#payload")).hasText(payload);
        assertThat(page.locator("#payload *")).hasCount(0);
        assertNull(page.evaluate("() => document.body.dataset.hacked"));
    }

    @Test
    public void results_are_shown_a_page_at_a_time()
    {
        for (int i = 1; i <= 23; i++)
        {
            browser.module().tapEvent(PRODUCER, marker + "-" + i, "paged " + marker);
        }
        Page page = search(OPERATOR, "?payloadContent=" + marker);
        assertThat(results(page)).hasCount(20);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 20 of 23");
        assertThat(page.locator(".pager a[rel=prev]")).hasCount(0);

        page.locator(".pager a[rel=next]").click();
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(3);
        assertThat(page.locator(".pager-summary")).hasText("Showing 21 to 23 of 23");
        assertThat(page.locator(".pager a[rel=next]")).hasCount(0);

        page.getByLabel("Results per page").selectOption("50");
        submitSearch(page);
        assertThat(results(page)).hasCount(23);
    }

    @Test
    public void search_by_flow_component_and_time()
    {
        browser.module().tapEvent("Scheduled Consumer", marker, "timed " + marker);
        Page page = search(VIEWER, "?payloadContent=" + marker);
        assertThat(results(page)).hasCount(1);

        page.getByLabel("Flow").selectOption(FLOW_NAME);
        page.getByLabel("Component").fill("Scheduled Consumer");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);

        page.getByLabel("Component").fill(PRODUCER);
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No wiretap events match the search.");

        page.getByLabel("Component").fill("");
        page.getByLabel("From").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No wiretap events match the search.");

        page.getByLabel("From").fill("2000-01-01T00:00:00");
        page.getByLabel("Until").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
    }

    @Test
    public void unknown_event_says_so()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        Page page = search(VIEWER, "?event=987654321");
        assertThat(page.locator("#page-body")).containsText("There is no wiretap event 987654321 in this module.");
    }
}
