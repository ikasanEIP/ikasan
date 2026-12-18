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
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;
import static org.junit.Assert.*;

/**
 * The Exclusions page: both tabs, one exclusion with its error, resubmitting and ignoring, and one action. Each test
 * uses its own marker as event id or "actioned by", and searches by it, because the module is shared.
 */
public class ExclusionsPageTest
{
    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private String marker;

    @Before
    public void setUp()
    {
        marker = "ui" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** An error that excluded an event with the marker as event id, and its exclusion; returns the error's uri. */
    private String excludedEvent(String flowName, String payload, boolean harvested)
    {
        String uri = browser.module().reportError(
            TestError.of(marker + "-component", "failed " + marker, payload).inFlow(flowName).withAction("ExcludeEvent"));
        browser.module().exclude(flowName, uri, marker, payload, harvested);
        return uri;
    }

    private Page open(TestUser user, String query)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("exclusions" + query));
        waitUntilLoaded(page);
        return page;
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

    private static Locator link(Page page, String name)
    {
        return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private void submitSearch(Page page)
    {
        button(page, "Search").click();
        page.waitForURL("**/exclusions?**");
        waitUntilLoaded(page);
    }

    // ---- Exclusions tab ----

    @Test
    public void read_console_user_finds_an_exclusion_and_sees_its_error_but_cannot_action_it()
    {
        String uri = excludedEvent(FLOW_NAME, "{\"order\":1}", false);

        Page page = open(VIEWER, "");
        page.getByLabel("Event id").fill(marker);
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
        assertThat(results(page).first()).containsText(FLOW_NAME);
        assertThat(results(page).first()).containsText(marker + "-component");
        assertThat(results(page).first()).containsText("failed " + marker);
        assertThat(results(page).first().locator("td").last()).hasText("No");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(section(page, "Exclusion")).containsText(marker);
        assertThat(section(page, "Exclusion")).containsText(FLOW_NAME);
        assertThat(section(page, "Error")).containsText(marker + "-component");
        assertThat(section(page, "Error")).containsText("failed " + marker);
        assertThat(section(page, "Resubmit or ignore")).containsText("needs the write level");
        assertThat(section(page, "Resubmit or ignore").locator("button")).hasCount(0);

        link(page, "Open the error, with its stack trace and event").click();
        waitUntilLoaded(page);
        assertTrue(page.url(), page.url().endsWith("/errors?error=" + encode(uri)));
        assertThat(page.locator("#payload")).hasText("{\n  \"order\": 1\n}");
    }

    @Test
    public void exclusion_whose_error_is_no_longer_held_says_so()
    {
        String uri = "-" + Math.abs(marker.hashCode());
        browser.module().exclude(FLOW_NAME, uri, marker, marker, false);
        Page page = open(VIEWER, "?identifier=" + marker);
        assertThat(results(page).first()).containsText("The module no longer holds the error.");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(section(page, "Error")).containsText("no longer holds the error");
    }

    @Test
    public void results_are_shown_a_page_at_a_time()
    {
        for (int i = 1; i <= 23; i++)
        {
            browser.module().exclude(ORDER_FLOW_NAME, marker + "-uri-" + i, marker + "-" + i, "paged", false);
        }
        Page page = open(VIEWER, "?flow=" + encode(ORDER_FLOW_NAME));
        assertThat(results(page)).hasCount(20);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 20 of 23");

        page.locator(".pager a[rel=next]").click();
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(3);

        page.getByLabel("Results per page").selectOption("50");
        submitSearch(page);
        assertThat(results(page)).hasCount(23);
        assertThat(page.getByLabel("Flow")).hasValue(ORDER_FLOW_NAME);
    }

    @Test
    public void search_by_flow_and_time()
    {
        excludedEvent(FLOW_NAME, "in the scheduled flow", false);
        Page page = open(VIEWER, "?identifier=" + marker);
        assertThat(results(page)).hasCount(1);

        page.getByLabel("Flow").selectOption(ORDER_FLOW_NAME);
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No exclusions match the search.");

        page.getByLabel("Flow").selectOption(FLOW_NAME);
        page.getByLabel("From").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No exclusions match the search.");

        page.getByLabel("From").fill("2000-01-01T00:00:00");
        page.getByLabel("Until").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
        assertThat(page.getByLabel("Event id")).hasValue(marker);
    }

    // ---- resubmit and ignore ----

    @Test
    public void write_console_user_resubmits_an_exclusion()
    {
        String payload = "resubmit me " + marker;
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, payload, false);
        Page page = open(OPERATOR, "?exclusion=" + encode(uri));
        String[] question = new String[1];
        page.onceDialog(dialog -> { question[0] = dialog.message(); dialog.accept(); });

        button(page, "Resubmit").click();
        page.waitForURL("**?tab=actioned&exclusion=" + encode(uri));
        waitUntilLoaded(page);
        assertTrue(question[0], question[0].startsWith("Resubmit event " + marker + " to " + RESUBMISSION_FLOW_NAME + "?"));
        assertThat(page.locator("#flash-banner")).hasText("The event was resubmitted.");
        assertTrue(page.url(), page.url().contains("tab=actioned"));
        assertThat(section(page, "Action")).containsText("Resubmitted");
        assertThat(section(page, "Action")).containsText(OPERATOR.username());
        assertTrue(browser.module().resubmittedEvents().contains(payload));

        page.navigate(browser.module().url("exclusions?identifier=" + marker));
        waitUntilLoaded(page);
        assertThat(page.locator("#results tbody")).containsText("No exclusions match the search.");

        page.navigate(browser.module().url("system-events?subject="
            + encode(MODULE_NAME + "-" + RESUBMISSION_FLOW_NAME + ":" + uri)));
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(1);
        assertThat(results(page).first()).containsText("Resubmitting Exclusion");
        assertThat(results(page).first()).containsText(OPERATOR.username());
    }

    @Test
    public void write_console_user_ignores_an_exclusion()
    {
        String payload = "ignore me " + marker;
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, payload, false);
        Page page = open(OPERATOR, "?exclusion=" + encode(uri));
        page.onceDialog(dialog -> dialog.accept());

        button(page, "Ignore").click();
        page.waitForURL("**?tab=actioned&exclusion=" + encode(uri));
        waitUntilLoaded(page);
        assertThat(page.locator("#flash-banner")).hasText("The event was ignored.");
        assertThat(section(page, "Action")).containsText("Ignored");
        assertThat(section(page, "Action")).containsText(OPERATOR.username());
        assertFalse(browser.module().resubmittedEvents().contains(payload));
    }

    @Test
    public void cancelling_the_question_changes_nothing()
    {
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, "cancelled " + marker, false);
        Page page = open(OPERATOR, "?exclusion=" + encode(uri));
        page.onceDialog(dialog -> dialog.dismiss());

        button(page, "Ignore").click();
        assertThat(button(page, "Ignore")).isEnabled();
        assertTrue(page.url(), page.url().contains("exclusion="));

        page.navigate(browser.module().url("exclusions?identifier=" + marker));
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(1);
    }

    @Test
    public void harvested_exclusion_cannot_be_actioned_in_the_console()
    {
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, "harvested " + marker, true);
        Page page = open(ADMIN, "?identifier=" + marker);
        assertThat(results(page).first().locator("td").last()).hasText("Yes");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        assertThat(page.locator("#harvested-note")).containsText("Resubmit or ignore it from the Dashboard");
        assertThat(section(page, "Resubmit or ignore").locator("button")).hasCount(0);
        assertThat(section(page, "Exclusion")).containsText(java.util.regex.Pattern.compile("HarvestedYes, \\d{4}-"));
        assertNotNull(uri);
    }

    @Test
    public void refused_resubmission_keeps_the_page_and_shows_why()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String uri = excludedEvent(FLOW_NAME, "stopped flow " + marker, false);
        Page page = open(OPERATOR, "?exclusion=" + encode(uri));
        page.onceDialog(dialog -> dialog.accept());

        button(page, "Resubmit").click();
        assertThat(page.locator("#error-banner")).containsText("cannot be resubmitted when the flow");
        assertTrue(page.url(), page.url().contains("exclusion="));
        assertThat(button(page, "Resubmit")).isEnabled();
    }

    // ---- several exclusions at once ----

    /** As excludedEvent, excluded the given number of seconds ago, so that tests know which is oldest. */
    private String excludedEvent(String flowName, String payload, boolean harvested, int secondsAgo)
    {
        String uri = browser.module().reportError(
            TestError.of(marker + "-component", "failed " + marker, payload).inFlow(flowName).withAction("ExcludeEvent"));
        browser.module().exclude(flowName, uri, marker, payload, harvested, System.currentTimeMillis() - secondsAgo * 1000L);
        return uri;
    }

    private static Locator selectAll(Page page)
    {
        return page.getByLabel("Select all exclusions", new Page.GetByLabelOptions().setExact(true));
    }

    private static Locator groupButton(Page page, String name)
    {
        return page.locator("#exclusion-group").getByRole(AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName(name).setExact(true));
    }

    /** The payloads given, in the order the resubmission flow received them. */
    private List<Object> resubmittedInOrder(String... payloads)
    {
        List<String> wanted = List.of(payloads);
        return browser.module().resubmittedEvents().stream().filter(wanted::contains).toList();
    }

    private static void reloadedWith(Page page, String message)
    {
        assertThat(page.locator("#flash-banner")).containsText(message);
        waitUntilLoaded(page);
    }

    @Test
    public void read_console_user_cannot_select_exclusions()
    {
        excludedEvent(RESUBMISSION_FLOW_NAME, "not selectable " + marker, false);
        Page page = open(VIEWER, "?identifier=" + marker);
        assertThat(results(page)).hasCount(1);
        assertThat(page.locator("#results input[type=checkbox]")).hasCount(0);
        assertThat(page.locator("#exclusion-group")).hasCount(0);
    }

    @Test
    public void harvested_exclusions_cannot_be_selected()
    {
        excludedEvent(RESUBMISSION_FLOW_NAME, "harvested " + marker, true, 30);
        excludedEvent(RESUBMISSION_FLOW_NAME, "first " + marker, false, 20);
        excludedEvent(RESUBMISSION_FLOW_NAME, "second " + marker, false, 10);
        Page page = open(OPERATOR, "?identifier=" + marker);
        assertThat(page.locator("#exclusion-group")).isHidden();
        Locator harvestedBox = results(page).last().locator("input.exclusion-select");
        assertThat(harvestedBox).isDisabled();
        assertThat(harvestedBox).hasAttribute("title", Pattern.compile("from the Dashboard"));

        results(page).first().locator("input.exclusion-select").check();
        assertThat(page.locator("#exclusion-group-count")).hasText("1 of 2 exclusions selected");
        assertEquals(Boolean.TRUE, selectAll(page).evaluate("box => box.indeterminate"));

        selectAll(page).check();
        assertThat(page.locator("#exclusion-group-count")).hasText("2 of 2 exclusions selected");
        assertThat(harvestedBox).not().isChecked();
        assertThat(page.locator("#exclusion-group")).containsText("Processed oldest first");

        selectAll(page).uncheck();
        assertThat(page.locator("#exclusion-group")).isHidden();
    }

    @Test
    public void write_console_user_resubmits_several_exclusions_oldest_first()
    {
        String oldest = "oldest " + marker;
        String middle = "middle " + marker;
        String newest = "newest " + marker;
        String oldestUri = excludedEvent(RESUBMISSION_FLOW_NAME, oldest, false, 30);
        excludedEvent(RESUBMISSION_FLOW_NAME, newest, false, 10);
        excludedEvent(RESUBMISSION_FLOW_NAME, middle, false, 20);
        Page page = open(OPERATOR, "?identifier=" + marker);
        assertThat(results(page)).hasCount(3);

        selectAll(page).check();
        String[] question = new String[1];
        page.onceDialog(dialog -> { question[0] = dialog.message(); dialog.accept(); });
        groupButton(page, "Resubmit").click();
        reloadedWith(page, "Resubmitted 3 events, oldest first: " + marker + " (");
        assertEquals("Resubmit 3 events, oldest first? Each is sent back into its flow, one at a time.", question[0]);

        assertEquals(List.of(oldest, middle, newest), resubmittedInOrder(oldest, middle, newest));
        assertThat(page.locator("#results tbody")).containsText("No exclusions match the search.");
        assertThat(page.locator("#error-banner")).isHidden();

        page.navigate(browser.module().url("exclusions?tab=actioned&exclusion=" + encode(oldestUri)));
        waitUntilLoaded(page);
        assertThat(section(page, "Action")).containsText("Resubmitted");
        assertThat(section(page, "Action")).containsText(OPERATOR.username());
    }

    @Test
    public void write_console_user_ignores_several_exclusions()
    {
        String first = "ignore first " + marker;
        String second = "ignore second " + marker;
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, first, false, 20);
        excludedEvent(RESUBMISSION_FLOW_NAME, second, false, 10);
        Page page = open(OPERATOR, "?identifier=" + marker);

        selectAll(page).check();
        String[] question = new String[1];
        page.onceDialog(dialog -> { question[0] = dialog.message(); dialog.accept(); });
        groupButton(page, "Ignore").click();
        reloadedWith(page, "Ignored 2 events: ");
        assertEquals("Ignore 2 events? They are dropped and are not processed.", question[0]);
        assertThat(page.locator("#results tbody")).containsText("No exclusions match the search.");
        assertTrue(resubmittedInOrder(first, second).isEmpty());

        page.navigate(browser.module().url("exclusions?tab=actioned&exclusion=" + encode(uri)));
        waitUntilLoaded(page);
        assertThat(section(page, "Action")).containsText("Ignored");
    }

    @Test
    public void after_a_failure_the_user_skips_it_and_the_rest_are_resubmitted()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String oldest = "skip oldest " + marker;
        String newest = "skip newest " + marker;
        excludedEvent(RESUBMISSION_FLOW_NAME, oldest, false, 30);
        excludedEvent(FLOW_NAME, "stopped flow " + marker, false, 20);
        excludedEvent(RESUBMISSION_FLOW_NAME, newest, false, 10);
        Page page = open(OPERATOR, "?identifier=" + marker);

        selectAll(page).check();
        page.onceDialog(dialog -> dialog.accept());
        groupButton(page, "Resubmit").click();

        Locator failure = page.locator("#failure-dialog");
        assertThat(failure).isVisible();
        assertThat(failure).containsText("Resubmitting failed");
        assertThat(failure).containsText("Event " + marker + " in " + FLOW_NAME);
        assertThat(failure).containsText("cannot be resubmitted when the flow");
        assertThat(failure).containsText("1 more after this one");
        failure.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Skip and continue")).click();

        reloadedWith(page, "Resubmitted 2 events, oldest first");
        assertThat(page.locator("#flash-banner")).containsText("Skipped 1: " + marker + " (");
        assertThat(page.locator("#error-banner")).containsText("1 failed");
        assertThat(page.locator("#error-banner")).containsText("cannot be resubmitted when the flow");
        assertEquals(List.of(oldest, newest), resubmittedInOrder(oldest, newest));
        assertThat(results(page)).hasCount(1);
        assertThat(results(page).first()).containsText(FLOW_NAME);
    }

    @Test
    public void after_a_failure_the_user_stops_and_the_rest_are_left()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String oldest = "stop oldest " + marker;
        String newest = "stop newest " + marker;
        excludedEvent(RESUBMISSION_FLOW_NAME, oldest, false, 30);
        excludedEvent(FLOW_NAME, "stopped flow " + marker, false, 20);
        excludedEvent(RESUBMISSION_FLOW_NAME, newest, false, 10);
        Page page = open(OPERATOR, "?identifier=" + marker);

        selectAll(page).check();
        page.onceDialog(dialog -> dialog.accept());
        groupButton(page, "Resubmit").click();
        page.locator("#failure-dialog").getByRole(AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName("Stop").setExact(true)).click();

        reloadedWith(page, "Resubmitted 1 event, oldest first");
        assertThat(page.locator("#flash-banner")).containsText("2 events left as they were.");
        assertThat(page.locator("#error-banner")).containsText("stopped at " + marker);
        assertEquals(List.of(oldest), resubmittedInOrder(oldest, newest));
        assertThat(results(page)).hasCount(2);
    }

    @Test
    public void cancelling_the_group_question_changes_nothing()
    {
        excludedEvent(RESUBMISSION_FLOW_NAME, "cancel one " + marker, false, 20);
        excludedEvent(RESUBMISSION_FLOW_NAME, "cancel two " + marker, false, 10);
        Page page = open(OPERATOR, "?identifier=" + marker);

        selectAll(page).check();
        page.onceDialog(dialog -> dialog.dismiss());
        groupButton(page, "Ignore").click();
        assertThat(groupButton(page, "Ignore")).isEnabled();
        assertThat(page.locator("#flash-banner")).isHidden();

        page.navigate(browser.module().url("exclusions?identifier=" + marker));
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(2);
    }

    @Test
    public void read_console_user_cannot_resubmit_through_the_api()
    {
        browser.expectConsoleError(error -> error.contains("403"));
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, "refused " + marker, false);
        Page page = open(VIEWER, "?exclusion=" + encode(uri));
        Object status = page.evaluate("async (uri) => { const api = await import('./assets/js/api.js'); "
            + "try { await api.put('rest/resubmission', { moduleName: '" + MODULE_NAME + "', flowName: '"
            + RESUBMISSION_FLOW_NAME + "', errorUri: uri, action: 'resubmit' }); return 200; } "
            + "catch (error) { return error.status; } }", uri);
        assertEquals(403, ((Number) status).intValue());

        page.navigate(browser.module().url("exclusions?identifier=" + marker));
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(1);
    }

    @Test
    public void resubmitting_without_the_csrf_token_is_refused()
    {
        browser.expectConsoleError(error -> error.contains("403"));
        String payload = "no token " + marker;
        String uri = excludedEvent(RESUBMISSION_FLOW_NAME, payload, false);
        Page page = open(OPERATOR, "?exclusion=" + encode(uri));
        Object status = page.evaluate("async (uri) => (await fetch('rest/resubmission', { method: 'PUT', "
            + "credentials: 'same-origin', headers: { 'Content-Type': 'application/json' }, "
            + "body: JSON.stringify({ moduleName: '" + MODULE_NAME + "', flowName: '" + RESUBMISSION_FLOW_NAME
            + "', errorUri: uri, action: 'resubmit' }) })).status", uri);
        assertEquals(403, ((Number) status).intValue());
        assertFalse(browser.module().resubmittedEvents().contains(payload));

        page.navigate(browser.module().url("exclusions?identifier=" + marker));
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(1);
    }

    @Test
    public void unknown_exclusion_says_so()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        Page page = open(VIEWER, "?exclusion=987654321");
        assertThat(page.locator("#page-body")).containsText("There is no exclusion 987654321 in this module.");
    }

    @Test
    public void actioned_exclusion_opened_by_its_old_address_says_what_was_done()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String uri = "-" + Math.abs(marker.hashCode());
        browser.module().actionExclusion(uri, marker, "ignored");
        Page page = open(VIEWER, "?exclusion=" + encode(uri));
        assertThat(page.locator("#page-body")).containsText("This exclusion was ignored by " + marker);
        link(page, "See what was done.").click();
        waitUntilLoaded(page);
        assertThat(section(page, "Action")).containsText("Ignored");
    }

    // ---- Actioned tab ----

    @Test
    public void actioned_tab_searches_by_action_and_user_and_opens_one()
    {
        browser.module().actionExclusion(marker + "-1", marker, "re-submitted");
        browser.module().actionExclusion(marker + "-2", marker, "ignored");

        Page page = open(VIEWER, "");
        link(page, "Actioned").click();
        waitUntilLoaded(page);
        assertTrue(page.url(), page.url().endsWith("?tab=actioned"));
        page.getByLabel("Actioned by").fill(marker);
        submitSearch(page);
        assertThat(results(page)).hasCount(2);
        assertThat(results(page).first()).containsText("Ignored");
        assertThat(results(page).nth(1)).containsText("Resubmitted");

        page.getByLabel("Action", new Page.GetByLabelOptions().setExact(true)).selectOption("re-submitted");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
        assertThat(link(page, "Actioned")).hasAttribute("aria-current", "page");

        results(page).first().getByRole(AriaRole.LINK).click();
        waitUntilLoaded(page);
        Locator action = section(page, "Action");
        assertThat(action).containsText("Resubmitted");
        assertThat(action).containsText(marker);
        assertThat(action).containsText(FLOW_NAME);

        link(page, "Actioned").first().click();
        waitUntilLoaded(page);
        assertThat(page.getByLabel("Actioned by")).hasValue(marker);
    }

    @Test
    public void actioned_tab_searches_by_flow_and_time()
    {
        browser.module().actionExclusion(marker + "-1", marker, "ignored");
        Page page = open(VIEWER, "?tab=actioned&actionedBy=" + marker);
        assertThat(results(page)).hasCount(1);

        page.getByLabel("Flow").selectOption(ORDER_FLOW_NAME);
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No actioned exclusions match the search.");

        page.getByLabel("Flow").selectOption(FLOW_NAME);
        page.getByLabel("From").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(page.locator("#results tbody")).containsText("No actioned exclusions match the search.");

        page.getByLabel("From").fill("2000-01-01T00:00:00");
        page.getByLabel("Until").fill("2099-01-01T00:00:00");
        submitSearch(page);
        assertThat(results(page)).hasCount(1);
        assertThat(link(page, "Actioned")).hasAttribute("aria-current", "page");
    }

    @Test
    public void actioned_results_are_shown_a_page_at_a_time()
    {
        for (int i = 1; i <= 23; i++)
        {
            browser.module().actionExclusion(marker + "-uri-" + i, marker, "re-submitted");
        }
        Page page = open(VIEWER, "?tab=actioned&actionedBy=" + marker);
        assertThat(results(page)).hasCount(20);
        assertThat(page.locator(".pager-summary")).hasText("Showing 1 to 20 of 23");

        page.locator(".pager a[rel=next]").click();
        waitUntilLoaded(page);
        assertThat(results(page)).hasCount(3);
        assertTrue(page.url(), page.url().contains("tab=actioned"));

        page.getByLabel("Results per page").selectOption("50");
        submitSearch(page);
        assertThat(results(page)).hasCount(23);
        assertThat(page.getByLabel("Actioned by")).hasValue(marker);
    }

    @Test
    public void unknown_action_says_so()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        Page page = open(VIEWER, "?tab=actioned&exclusion=987654321");
        assertThat(page.locator("#page-body")).containsText("There is no action on exclusion 987654321 in this module.");
        link(page, "Actioned").click();
        waitUntilLoaded(page);
        assertTrue(page.url(), page.url().endsWith("?tab=actioned"));
    }

    // ---- links from the Errors page ----

    @Test
    public void errors_page_links_to_the_exclusion_and_its_action()
    {
        browser.expectConsoleError(error -> error.contains("404"));
        String uri = excludedEvent(FLOW_NAME, "linked " + marker, false);
        Page page = browser.login(VIEWER);
        page.navigate(browser.module().url("errors?error=" + encode(uri)));
        waitUntilLoaded(page);
        link(page, "Open the exclusion, to resubmit or ignore it").click();
        waitUntilLoaded(page);
        assertThat(section(page, "Exclusion")).containsText(marker);

        String actionedUri = browser.module().reportError(
            TestError.of(marker + "-other", "actioned " + marker, null).withAction("ExcludeEvent"));
        browser.module().actionExclusion(actionedUri, marker, "re-submitted");
        page.navigate(browser.module().url("errors?error=" + encode(actionedUri)));
        waitUntilLoaded(page);
        link(page, "Open the action").click();
        waitUntilLoaded(page);
        assertThat(section(page, "Action")).containsText(marker);
    }
}
