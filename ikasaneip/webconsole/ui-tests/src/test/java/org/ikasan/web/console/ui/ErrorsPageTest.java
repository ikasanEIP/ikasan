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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;
import static org.junit.Assert.*;

/**
 * The Errors page: search, paging, one error with its stack trace, event and exclusion. The errors are stored directly
 * through the error reporting DAO. Each test reports its errors against its own component name and searches by it,
 * because the module is shared.
 */
public class ErrorsPageTest
{
    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private String component;

    @Before
    public void setUp()
    {
        component = "ui-component-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String report(TestError error)
    {
        return browser.module().reportError(error);
    }

    private Page open(TestUser user, String query)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("errors" + query));
        waitUntilLoaded(page);
        return page;
    }

    private Page searchByComponent(TestUser user)
    {
        return open(user, "?componentName=" + encode(component));
    }

    private Page openError(TestUser user, String uri)
    {
        return open(user, "?error=" + encode(uri));
    }

    private static String encode(String text)
    {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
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
        page.waitForURL("**/errors?**");
        waitUntilLoaded(page);
    }

    @Test
    public void read_console_user_finds_errors_by_component_and_reads_one()
    {
        report(TestError.of(component, "first failure", "{\"order\":1}"));
        report(TestError.of(component, "second failure", "{\"order\":{\"id\":2}}"));

        Page page = open(VIEWER, "");
        page.getByLabel("Component").fill(component);
        submitSearch(page);
        assertThat(results(page)).hasCount(2);
        assertThat(results(page).first()).containsText("second failure");
        assertThat(results(page).first()).containsText(FLOW_NAME);
        assertThat(results(page).first()).containsText(component);
        assertThat(results(page).first()).containsText("IllegalStateException");
        assertThat(results(page).first()).containsText("Stop");
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 2 of 2");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        Locator error = section(page, "Error");
        assertThat(error).containsText("second failure");
        assertThat(error).containsText("java.lang.IllegalStateException");
        assertThat(error).containsText(component + "-event");
        assertThat(error).containsText("Harvested");
        assertThat(error).containsText("No");
        assertTrue(page.locator("#stack-trace").textContent()
            .startsWith("java.lang.IllegalStateException: second failure"));
        assertThat(page.locator("#stack-trace")).isHidden();
        page.getByText("Stack trace").click();
        assertThat(page.locator("#stack-trace")).isVisible();
        assertThat(page.locator("#payload")).hasText("{\n  \"order\": {\n    \"id\": 2\n  }\n}");
        assertThat(section(page, "Exclusion")).hasCount(0);
    }

    @Test
    public void search_is_kept_when_returning_from_an_error()
    {
        report(TestError.of(component, "kept", "kept"));
        Page page = searchByComponent(VIEWER);
        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);

        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Search results")).click();
        waitUntilLoaded(page);
        assertThat(page.getByLabel("Component")).hasValue(component);
        assertThat(results(page)).hasCount(1);

        page.goBack();
        waitUntilLoaded(page);
        assertThat(section(page, "Error")).containsText("kept");
    }

    @Test
    public void results_are_shown_a_page_at_a_time()
    {
        for (int i = 1; i <= 23; i++)
        {
            report(TestError.of(component, "paged " + i, null));
        }
        Page page = searchByComponent(OPERATOR);
        assertThat(results(page)).hasCount(20);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 20 of 23");
        assertThat(page.locator(".pager a[rel=prev]")).hasCount(0);

        page.locator(".pager a[rel=next]").click();
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(3);
        assertThat(page.locator(".pager-summary")).hasText("Showing 21 to 23 of 23");

        page.getByLabel("Results per page").selectOption("50");
        submitSearch(page);
        assertThat(results(page)).hasCount(23);
    }

    @Test
    public void search_by_flow_and_time()
    {
        report(TestError.of(component, "in the scheduled flow", null));
        report(TestError.of(component, "in the order flow", null).inFlow(ORDER_FLOW_NAME));
        Page page = searchByComponent(VIEWER);
        assertThat(results(page)).hasCount(2);

        page.getByLabel("Flow").selectOption(ORDER_FLOW_NAME);
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
        assertThat(results(page).first()).containsText("in the order flow");

        page.getByLabel("Flow").selectOption("");
        page.getByLabel("From").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No errors match the search.");

        page.getByLabel("From").fill("2000-01-01T00:00:00");
        page.getByLabel("Until").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(results(page)).hasCount(2);
    }

    @Test
    public void harvested_errors_say_so()
    {
        report(TestError.of(component, "copied to the dashboard", null).asHarvested());
        report(TestError.of(component, "still only in the module", null));
        Page page = searchByComponent(VIEWER);
        Locator harvestedRow = results(page).filter(new Locator.FilterOptions().setHasText("copied to the dashboard"));
        Locator notHarvestedRow = results(page).filter(new Locator.FilterOptions().setHasText("still only in the module"));
        assertThat(harvestedRow.locator("td").last()).hasText("Yes");
        assertThat(notHarvestedRow.locator("td").last()).hasText("No");

        harvestedRow.getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(section(page, "Error")).containsText(
            java.util.regex.Pattern.compile("HarvestedYes, \\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d"));
    }

    @Test
    public void flow_and_component_link_to_the_modules_page()
    {
        String uri = report(TestError.of("Dev Null Producer", "producer failed " + component, null));
        Page page = openError(VIEWER, uri);
        section(page, "Error").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Dev Null Producer")).click();
        waitUntilLoaded(page);
        assertTrue(page.url(), page.url().endsWith("/modules?flow=Scheduled+Flow&element=Dev+Null+Producer"));
        assertThat(page.locator("#page-body")).containsText("Dev Null Producer");

        page.goBack();
        waitUntilLoaded(page);
        section(page, "Error").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(FLOW_NAME)).click();
        waitUntilLoaded(page);
        assertTrue(page.url(), page.url().endsWith("/modules?flow=Scheduled+Flow"));
    }

    @Test
    public void excluded_event_waiting_for_a_decision()
    {
        String uri = report(TestError.of(component, "excluded", "{\"id\":1}").withAction("ExcludeEvent"));
        browser.module().exclude(uri, component + "-event", false);
        Page page = openError(VIEWER, uri);
        Locator exclusion = section(page, "Exclusion");
        assertThat(exclusion).containsText("The event was excluded from the flow. It waits to be resubmitted or ignored.");
        assertThat(exclusion).containsText(component + "-event");
        assertThat(exclusion).containsText("Harvested");
    }

    @Test
    public void excluded_event_that_was_resubmitted()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String uri = report(TestError.of(component, "resubmitted", null).withAction("ExcludeEvent"));
        browser.module().actionExclusion(uri, "operator", "re-submitted");
        Page page = openError(VIEWER, uri);
        Locator exclusion = section(page, "Exclusion");
        assertThat(exclusion).containsText("The excluded event was resubmitted.");
        assertThat(exclusion).containsText("operator");
    }

    @Test
    public void excluded_event_no_longer_held()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String uri = report(TestError.of(component, "gone", null).withAction("ExcludeEvent"));
        Page page = openError(VIEWER, uri);
        assertThat(section(page, "Exclusion")).containsText("no longer holds the exclusion");
    }

    @Test
    public void error_without_an_event_says_so()
    {
        String uri = report(TestError.of(component, "no event", null));
        Page page = openError(VIEWER, uri);
        assertThat(section(page, "Event")).containsText("No event was recorded with this error.");
    }

    @Test
    public void markup_in_errors_is_shown_as_text()
    {
        String markup = "<img src=x onerror=\"document.body.dataset.hacked='yes'\">";
        String uri = report(TestError.of(component, markup, markup));
        Page page = searchByComponent(VIEWER);
        assertThat(results(page).first()).containsText(markup);

        page = openError(VIEWER, uri);
        assertThat(section(page, "Error")).containsText(markup);
        assertThat(page.locator("#payload")).hasText(markup);
        assertThat(page.locator("#page-body img")).hasCount(0);
        assertNull(page.evaluate("() => document.body.dataset.hacked"));
    }

    @Test
    public void long_messages_are_shortened_in_the_results()
    {
        String message = "x".repeat(200);
        report(TestError.of(component, message, null));
        Page page = searchByComponent(VIEWER);
        Locator shortened = results(page).first().locator("[title='" + message + "']");
        assertThat(shortened).hasText("x".repeat(120) + "…");
    }

    @Test
    public void unknown_error_says_so()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        Page page = openError(VIEWER, "987654321");
        assertThat(page.locator("#page-body")).containsText("There is no error 987654321 in this module.");
    }
}
