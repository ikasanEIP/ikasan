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
import com.microsoft.playwright.Request;
import com.microsoft.playwright.options.AriaRole;
import org.junit.Rule;
import org.junit.Test;

import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;
import static org.junit.Assert.*;

/**
 * The Flows page: flows and their state, flow control, startup type, configuration and wiretap triggers, for each
 * role. The test module is shared by all tests, so a test that changes something puts it back.
 */
public class FlowsPageTest
{
    private static final String FLOW = "Scheduled Flow";

    private static final String CONSUMER = "Scheduled Consumer";

    private static final String PRODUCER = "Dev Null Producer";

    private static final String ORDER_FLOW = "Order Flow";

    private static final String CONVERTER = "Order Converter";

    private static final Locator.GetByLabelOptions EXACT = new Locator.GetByLabelOptions().setExact(true);

    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private Page open(TestUser user, String query)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("flows" + query));
        page.waitForSelector("#page-body[data-loaded=true]");
        return page;
    }

    private static String encode(String value)
    {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private Page openFlow(TestUser user)
    {
        return open(user, "?flow=" + encode(FLOW));
    }

    private Page openElement(TestUser user, String element)
    {
        return open(user, "?flow=" + encode(FLOW) + "&element=" + encode(element));
    }

    private static Locator button(Page page, String name)
    {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private static Locator section(Page page, String name)
    {
        return page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    /** Opens a folded section, such as the invoker configuration, unless it is open already. */
    private static Locator expand(Page page, String name)
    {
        Locator details = section(page, name).locator("details.fold");
        if (details.getAttribute("open") == null)
        {
            details.locator("summary").click();
        }
        return section(page, name);
    }

    /** Waits for the page to reload after a change and show the message the change left. */
    private void reloadedWith(Page page, String message)
    {
        assertThat(page.locator("#flash-banner")).hasText(message);
        waitUntilLoaded(page);
    }

    private static Locator flowRow(Page page)
    {
        return page.locator("#flows tbody tr", new Page.LocatorOptions().setHasText(FLOW));
    }

    private void waitUntilLoaded(Page page)
    {
        page.waitForSelector("#page-body[data-loaded=true]");
    }

    // ---- module view ----

    @Test
    public void read_console_user_sees_flows_and_their_state_but_no_controls()
    {
        Page page = open(VIEWER, "");
        assertThat(section(page, "Module")).containsText(MODULE_NAME);
        assertThat(section(page, "Module")).containsText("Console browser tests");
        assertThat(flowRow(page)).containsText("ScheduledConsumer");
        assertThat(flowRow(page).locator(".state")).hasText("stopped");
        assertThat(page.locator("#flows button")).hasCount(0);
        assertThat(page.locator("#flows th")).hasText(new String[] { "Flow", "Consumer", "State", "Since", "Startup" });
        assertThat(flowRow(page).locator("time.state-since")).hasText(TIME);
    }

    /** A time as the console shows it, "yyyy-MM-dd HH:mm:ss". */
    private static final Pattern TIME = Pattern.compile("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}$");

    @Test
    public void flow_shows_when_it_entered_its_state()
    {
        Page page = openFlow(VIEWER);
        assertThat(section(page, "Flow").locator(".card-header .state-change")).containsText("since");
        assertThat(section(page, "Flow").locator(".card-header time.state-since")).hasText(TIME);
    }

    @Test
    public void flow_name_state_since_and_buttons_share_one_line()
    {
        Page page = openFlow(OPERATOR);
        Locator header = section(page, "Flow").locator(".card-header");
        assertThat(header.locator("h2")).hasText(FLOW);
        assertThat(header.locator(".state")).hasText("stopped");
        assertThat(header.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Start").setExact(true)))
            .isVisible();
        double top = header.locator("h2").boundingBox().y;
        double bottom = top + header.locator("h2").boundingBox().height;
        for (Locator part : List.of(header.locator(".state"), header.locator("time.state-since"),
            header.locator("button").first()))
        {
            double middle = part.boundingBox().y + part.boundingBox().height / 2;
            assertTrue("not on the heading's line", middle > top && middle < bottom);
        }
    }

    @Test
    public void write_console_user_starts_pauses_resumes_and_stops_a_flow()
    {
        Page page = open(OPERATOR, "");
        Locator state = flowRow(page).locator(".state");
        try
        {
            assertThat(button(flowRow(page), "Pause")).hasCount(0);
            String stoppedSince = flowRow(page).locator("time.state-since").getAttribute("datetime");
            button(flowRow(page), "Start").click();
            reloadedWith(page, FLOW + " started.");
            assertThat(state).hasText("running");
            assertThat(flowRow(page).locator("time.state-since")).not().hasAttribute("datetime", stoppedSince);
            button(flowRow(page), "Pause").click();
            reloadedWith(page, FLOW + " paused.");
            assertThat(state).hasText("paused");
            button(flowRow(page), "Resume").click();
            reloadedWith(page, FLOW + " resumed.");
            assertThat(state).hasText("running");
            button(flowRow(page), "Stop").click();
            reloadedWith(page, FLOW + " stopped.");
            assertThat(state).hasText("stopped");
            button(flowRow(page), "Start paused").click();
            reloadedWith(page, FLOW + " started paused.");
            assertThat(state).hasText("paused");
        }
        finally
        {
            page.evaluate("async () => { const api = await import('./assets/js/api.js'); "
                + "await api.put('rest/moduleControl', { moduleName: '" + MODULE_NAME + "', flowName: '" + FLOW
                + "', action: 'stop' }); }");
        }
    }

    private static Locator button(Locator scope, String name)
    {
        return scope.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(name).setExact(true));
    }

    @Test
    public void only_an_administrator_sees_module_activation()
    {
        Page admin = open(ADMIN, "");
        assertThat(section(admin, "Module")).containsText("The module is activated.");
        assertThat(button(admin, "Deactivate")).isVisible();

        Page operator = open(OPERATOR, "");
        assertThat(section(operator, "Module")).not().containsText("activated");
        assertThat(button(operator, "Deactivate")).hasCount(0);
    }

    @Test
    public void flow_name_links_to_the_flow()
    {
        Page page = open(VIEWER, "");
        flowRow(page).getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(FLOW)).click();
        waitUntilLoaded(page);
        assertThat(section(page, "Flow")).containsText(FLOW);
        assertThat(page.locator(".breadcrumbs")).containsText("Flows");
    }

    // ---- acting on several flows ----

    private static final String RESUBMISSION_FLOW = RESUBMISSION_FLOW_NAME;

    private static Locator flowRow(Page page, String flowName)
    {
        return page.locator("#flows tbody tr", new Page.LocatorOptions()
            .setHas(page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(flowName).setExact(true))));
    }

    private static Locator selectBox(Page page, String flowName)
    {
        return page.getByLabel("Select " + flowName, EXACT_PAGE);
    }

    private static final Page.GetByLabelOptions EXACT_PAGE = new Page.GetByLabelOptions().setExact(true);

    private static Locator groupToolbar(Page page)
    {
        return page.locator("#flow-group");
    }

    /** Sends a request through the console's own API module, to put the shared test module back as it was. */
    private static void restore(Page page, String path, String body)
    {
        page.evaluate("async () => { const api = await import('./assets/js/api.js'); "
            + "await api.put('" + path + "', " + body + "); }");
    }

    private static void stop(Page page, String flowName)
    {
        restore(page, "rest/moduleControl", "{ moduleName: '" + MODULE_NAME + "', flowName: '" + flowName
            + "', action: 'stop' }");
    }

    private static void manual(Page page, String flowName)
    {
        restore(page, "rest/moduleControl/startupMode", "{ moduleName: '" + MODULE_NAME + "', flowName: '" + flowName
            + "', startupType: 'MANUAL', comment: '' }");
    }

    @Test
    public void read_console_user_cannot_select_flows()
    {
        Page page = open(VIEWER, "");
        assertThat(page.locator("#flows input[type=checkbox]")).hasCount(0);
        assertThat(groupToolbar(page)).hasCount(0);
    }

    @Test
    public void write_console_user_selects_some_or_all_flows()
    {
        Page page = open(OPERATOR, "");
        Locator all = page.getByLabel("Select all flows", EXACT_PAGE);
        assertThat(page.locator("#flows th").nth(1)).hasText("Flow");
        assertThat(groupToolbar(page)).isHidden();

        selectBox(page, FLOW).check();
        selectBox(page, ORDER_FLOW).check();
        assertThat(groupToolbar(page)).isVisible();
        assertThat(page.locator("#flow-group-count")).hasText("2 of 3 flows selected");
        assertThat(flowRow(page, FLOW)).hasClass(Pattern.compile("table-active"));
        assertFalse(all.isChecked());
        assertEquals(Boolean.TRUE, all.evaluate("box => box.indeterminate"));
        assertThat(button(groupToolbar(page), "Start")).isEnabled();
        assertThat(button(groupToolbar(page), "Pause")).isDisabled();

        all.check();
        assertThat(page.locator("#flow-group-count")).hasText("3 of 3 flows selected");
        assertThat(selectBox(page, RESUBMISSION_FLOW)).isChecked();
        assertEquals(Boolean.FALSE, all.evaluate("box => box.indeterminate"));
        // the resubmission flow is running, so it can be paused
        assertThat(button(groupToolbar(page), "Pause")).isEnabled();

        all.uncheck();
        assertThat(page.locator("#flows input.flow-select:checked")).hasCount(0);
        assertThat(groupToolbar(page)).isHidden();
    }

    @Test
    public void write_console_user_starts_and_stops_several_flows_together()
    {
        Page page = open(OPERATOR, "");
        try
        {
            selectBox(page, FLOW).check();
            selectBox(page, ORDER_FLOW).check();
            button(groupToolbar(page), "Start").click();
            reloadedWith(page, "2 flows started: " + FLOW + ", " + ORDER_FLOW + ".");
            assertThat(flowRow(page, FLOW).locator(".state")).hasText("running");
            assertThat(flowRow(page, ORDER_FLOW).locator(".state")).hasText("running");
            // the flows stay selected after the reload, so the next action can follow
            assertThat(selectBox(page, FLOW)).isChecked();
            assertThat(selectBox(page, ORDER_FLOW)).isChecked();
            assertThat(selectBox(page, RESUBMISSION_FLOW)).not().isChecked();

            // stopping asks nothing first
            button(groupToolbar(page), "Stop").click();
            reloadedWith(page, "2 flows stopped: " + FLOW + ", " + ORDER_FLOW + ".");
            assertThat(flowRow(page, FLOW).locator(".state")).hasText("stopped");
            assertThat(flowRow(page, ORDER_FLOW).locator(".state")).hasText("stopped");
            assertThat(flowRow(page, RESUBMISSION_FLOW).locator(".state")).hasText("running");
        }
        finally
        {
            stop(page, FLOW);
            stop(page, ORDER_FLOW);
        }
    }

    @Test
    public void group_action_skips_flows_whose_state_does_not_allow_it()
    {
        Page page = open(OPERATOR, "");
        try
        {
            selectBox(page, FLOW).check();
            selectBox(page, RESUBMISSION_FLOW).check();
            assertThat(button(groupToolbar(page), "Start")).hasAttribute("title", "Start 1 of the 2 selected flows.");
            button(groupToolbar(page), "Start").click();
            reloadedWith(page, "1 flow started: " + FLOW + ". Skipped 1, whose state does not allow it: "
                + RESUBMISSION_FLOW + " (running).");
            assertThat(flowRow(page, FLOW).locator(".state")).hasText("running");
            assertThat(flowRow(page, RESUBMISSION_FLOW).locator(".state")).hasText("running");
            assertThat(page.locator("#error-banner")).isHidden();
        }
        finally
        {
            stop(page, FLOW);
        }
    }

    @Test
    public void write_console_user_sets_the_startup_type_of_several_flows()
    {
        Page page = open(OPERATOR, "");
        try
        {
            selectBox(page, FLOW).check();
            selectBox(page, ORDER_FLOW).check();
            page.locator("#group-startup-type").selectOption("AUTOMATIC");
            button(groupToolbar(page), "Set startup type").click();
            reloadedWith(page, "Startup type set to automatic on 2 flows: " + FLOW + ", " + ORDER_FLOW + ".");
            assertThat(flowRow(page, FLOW)).containsText("automatic");
            assertThat(flowRow(page, ORDER_FLOW)).containsText("automatic");
            assertThat(flowRow(page, RESUBMISSION_FLOW)).containsText("manual");
        }
        finally
        {
            manual(page, FLOW);
            manual(page, ORDER_FLOW);
        }
    }

    @Test
    public void disabling_several_flows_needs_a_comment_and_asks_first()
    {
        Page page = open(OPERATOR, "");
        try
        {
            selectBox(page, FLOW).check();
            selectBox(page, ORDER_FLOW).check();
            page.locator("#group-startup-type").selectOption("DISABLED");
            assertThat(button(groupToolbar(page), "Set startup type")).isDisabled();
            assertThat(page.locator("#group-startup-hint")).containsText("Give a comment");

            page.locator("#group-startup-comment").fill("Off for the browser test");
            assertThat(button(groupToolbar(page), "Set startup type")).isEnabled();

            // cancelling changes nothing
            String[] question = new String[1];
            page.onceDialog(dialog -> { question[0] = dialog.message(); dialog.dismiss(); });
            button(groupToolbar(page), "Set startup type").click();
            assertThat(page.locator("#flash-banner")).isHidden();
            assertEquals("Disable 2 flows? They cannot be started until their startup type is changed.", question[0]);
            assertThat(flowRow(page, FLOW)).containsText("manual");

            page.onceDialog(dialog -> dialog.accept());
            button(groupToolbar(page), "Set startup type").click();
            reloadedWith(page, "Startup type set to disabled on 2 flows: " + FLOW + ", " + ORDER_FLOW + ".");
            assertThat(flowRow(page, FLOW)).containsText("disabled");
            assertThat(flowRow(page, ORDER_FLOW)).containsText("disabled");

            page.navigate(browser.module().url("flows?flow=" + encode(ORDER_FLOW)));
            waitUntilLoaded(page);
            expand(page, "Startup type");
            assertThat(page.locator("#startup-comment")).hasValue("Off for the browser test");
        }
        finally
        {
            manual(page, FLOW);
            manual(page, ORDER_FLOW);
        }
    }

    // ---- flow view ----

    @Test
    public void flow_lists_its_components_in_the_order_events_pass_through_them()
    {
        Page page = openFlow(VIEWER);
        Locator names = page.locator("#flow-elements tbody tr td:nth-child(2)");
        assertThat(names).hasText(new String[] { CONSUMER, PRODUCER });
        assertThat(page.locator("#flow-elements tbody tr").first()).containsText("Consumer");
        assertThat(page.locator("#flow-elements tbody tr").first()).containsText("yes");
        assertThat(page.locator("#flow-elements tbody tr").last()).containsText("end of flow");
    }

    @Test
    public void flow_lists_each_route_of_a_router_after_the_router()
    {
        Page page = open(VIEWER, "?flow=" + encode(ORDER_FLOW));
        assertThat(page.locator("#flow-elements th")).hasText(
            new String[] { "Step", "Component", "Type", "Next", "Wiretap", "Own configuration" });
        assertThat(page.locator("#flow-elements tbody tr td:first-child")).hasText(new String[] { "1", "2", "3", "4", "5", "6" });
        assertThat(page.locator("#flow-elements tbody tr td:nth-child(2)")).hasText(new String[] {
            "Order Consumer", "Order Filter", CONVERTER, "Order Router", "Large Order Producer", "Small Order Producer" });
        assertThat(page.locator("#flow-elements tbody tr td:nth-child(3)")).hasText(new String[] {
            "Consumer", "Filter", "Converter", "SingleRecipientRouter", "Producer", "Producer" });
        Locator router = page.locator("#flow-elements tbody tr").nth(3);
        assertThat(router.locator("td:nth-child(4)")).containsText("large: Large Order Producer");
        assertThat(router.locator("td:nth-child(4)")).containsText("Small Order Producer");
        assertThat(page.locator("#flow-elements tbody tr td:last-child")).hasText(
            new String[] { "yes", "no", "yes", "no", "no", "no" });
    }

    @Test
    public void write_console_user_goes_from_the_flow_to_a_component_and_sets_both_its_configurations()
    {
        Page page = open(OPERATOR, "?flow=" + encode(ORDER_FLOW));
        page.onDialog(dialog -> dialog.accept());
        page.locator("#flow-elements tbody td:nth-child(2)").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(CONVERTER)).click();
        waitUntilLoaded(page);
        Locator component = section(page, "Component");
        assertThat(component).containsText("3 of 6");
        assertThat(component.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Order Filter"))).isVisible();
        assertThat(component.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Order Router"))).isVisible();

        Locator configuration = section(page, "Component configuration");
        assertThat(section(page, "Invoker configuration").locator("summary")).containsText("all off");
        assertThat(section(page, "Invoker configuration").locator("summary .storage-badge")).hasText("not stored");
        Locator invoker = expand(page, "Invoker configuration");
        try
        {
            assertThat(configuration.getByLabel("currency", EXACT)).hasValue("GBP");
            configuration.getByLabel("currency", EXACT).fill("EUR");
            configuration.getByLabel("largeOrderThreshold", EXACT).fill("5000");
            button(configuration, "Save").click();
            reloadedWith(page, "Component configuration saved.");

            invoker = expand(page, "Invoker configuration");
            invoker.getByLabel("captureMetrics", EXACT).check();
            invoker.getByLabel("snapEvent", EXACT).check();
            button(invoker, "Save").click();
            reloadedWith(page, "Invoker configuration saved.");

            assertThat(section(page, "Invoker configuration").locator("details")).hasAttribute("open", "");
            assertThat(section(page, "Invoker configuration").locator("summary")).containsText("on: captureMetrics, snapEvent");
            assertThat(section(page, "Invoker configuration").locator("summary .storage-badge")).hasText("stored");
            assertThat(configuration.locator(".card-header .storage-badge")).hasText("stored");
            assertThat(configuration.getByLabel("currency", EXACT)).hasValue("EUR");
            assertThat(configuration.getByLabel("largeOrderThreshold", EXACT)).hasValue("5000");
            assertThat(invoker.getByLabel("captureMetrics", EXACT)).isChecked();
            assertThat(invoker.getByLabel("snapEvent", EXACT)).isChecked();
            assertThat(invoker.getByLabel("dynamicConfiguration", EXACT)).not().isChecked();
        }
        finally
        {
            button(configuration, "Delete stored configuration").click();
            reloadedWith(page, "Component configuration deleted: the default is shown.");
            invoker = expand(page, "Invoker configuration");
            button(invoker, "Delete stored configuration").click();
            reloadedWith(page, "Invoker configuration deleted: the default is shown.");
            assertThat(section(page, "Invoker configuration").locator("summary")).containsText("all off");
        }
    }

    @Test
    public void read_console_user_sees_the_startup_type_but_cannot_change_it()
    {
        Page page = openFlow(VIEWER);
        assertThat(section(page, "Startup type").locator("summary")).containsText("manual");
        expand(page, "Startup type");
        assertThat(section(page, "Startup type").locator("dl")).containsText("manual");
        assertThat(page.locator("#startup-type")).hasCount(0);
        assertThat(section(page, "Flow").locator("button")).hasCount(0);
    }

    @Test
    public void write_console_user_changes_the_startup_type_and_must_give_a_comment_to_disable()
    {
        browser.expectConsoleError(error -> error.contains("400"));
        Page page = openFlow(OPERATOR);
        try
        {
            expand(page, "Startup type");
            page.locator("#startup-type").selectOption("DISABLED");
            page.locator("#startup-comment").fill("");
            button(page, "Save").first().click();
            assertThat(page.locator("#error-banner")).containsText("Comment must be provided");
            assertThat(page.locator("#startup-type")).hasValue("DISABLED");

            page.locator("#startup-comment").fill("Off for the browser test");
            button(page, "Save").first().click();
            reloadedWith(page, "Startup type saved.");
            assertThat(section(page, "Startup type").locator("details")).hasAttribute("open", "");
            assertThat(page.locator("#startup-type")).hasValue("DISABLED");
            assertThat(page.locator("#startup-comment")).hasValue("Off for the browser test");
            assertThat(section(page, "Startup type").locator("summary")).containsText("disabled");
            page.navigate(browser.module().url("flows"));
            waitUntilLoaded(page);
            assertThat(flowRow(page)).containsText("disabled");
        }
        finally
        {
            page.evaluate("async () => { const api = await import('./assets/js/api.js'); "
                + "await api.put('rest/moduleControl/startupMode', { moduleName: '" + MODULE_NAME + "', flowName: '"
                + FLOW + "', startupType: 'MANUAL', comment: '' }); }");
        }
    }

    @Test
    public void unknown_flow_says_so()
    {
        Page page = open(VIEWER, "?flow=no-such-flow");
        assertThat(page.locator("#page-body")).containsText("There is no flow called no-such-flow.");
    }

    // ---- flow element view and configuration ----

    @Test
    public void component_shows_its_implementation_and_the_components_before_and_after_it()
    {
        Page page = openElement(VIEWER, CONSUMER);
        Locator element = section(page, "Component");
        assertThat(element).containsText("org.ikasan.component.endpoint.quartz.consumer.ScheduledConsumer");
        assertThat(element).containsText("nothing: this is the consumer");
        element.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(PRODUCER)).click();
        waitUntilLoaded(page);
        element = section(page, "Component");
        assertThat(element).containsText("2 of 2");
        assertThat(element).containsText("nothing: this is the last component");
        assertThat(element.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(CONSUMER))).isVisible();
        assertThat(section(page, "Component configuration")).containsText("no configuration of its own");
        assertThat(expand(page, "Invoker configuration").getByLabel("captureMetrics", EXACT)).isVisible();
    }

    @Test
    public void wiretap_triggers_come_straight_after_the_component()
    {
        Page page = openElement(VIEWER, CONSUMER);
        Object sections = page.evaluate("() => [...document.querySelectorAll('#page-body section[aria-label]')]"
            + ".map((section) => section.getAttribute('aria-label'))");
        assertEquals(List.of("Component", "Wiretap triggers", "Invoker configuration", "Component configuration"),
            sections);
    }

    @Test
    public void read_console_user_sees_configuration_read_only()
    {
        Page page = openElement(VIEWER, CONSUMER);
        Locator configuration = section(page, "Component configuration");
        assertThat(configuration.getByLabel("cronExpression", EXACT)).hasValue("0 0 0 1 1 ?");
        assertThat(configuration.getByLabel("cronExpression", EXACT)).isDisabled();
        assertThat(configuration.locator("button")).hasCount(0);
    }

    @Test
    public void write_console_user_saves_and_deletes_a_configuration()
    {
        Page page = openElement(OPERATOR, CONSUMER);
        page.onDialog(dialog -> dialog.accept());
        Locator configuration = section(page, "Component configuration");
        try
        {
            assertThat(configuration.locator(".storage-badge")).hasText("not stored");
            assertThat(configuration.locator(".configuration-storage")).containsText("uiTestScheduledConsumer");
            assertThat(button(configuration, "Delete stored configuration")).hasCount(0);
            configuration.getByLabel("cronExpression", EXACT).fill("0 0 0 1 2 ?");
            configuration.getByLabel("eager", EXACT).check();
            configuration.getByLabel("maxEagerCallbacks", EXACT).fill("3");
            button(configuration, "Save").click();
            reloadedWith(page, "Component configuration saved.");
            assertThat(configuration.locator(".storage-badge")).hasText("stored");
            assertThat(configuration.locator(".configuration-storage")).containsText("Stored in the database");
            assertThat(configuration.locator(".configuration-storage")).containsText("uiTestScheduledConsumer");
            assertThat(configuration.getByLabel("cronExpression", EXACT)).hasValue("0 0 0 1 2 ?");
            assertThat(configuration.getByLabel("eager", EXACT)).isChecked();
            assertThat(configuration.getByLabel("maxEagerCallbacks", EXACT)).hasValue("3");

            // Saving a stored configuration again sends each parameter's database id back, so that the server
            // updates the stored rows.
            configuration.getByLabel("maxEagerCallbacks", EXACT).fill("4");
            Request update = page.waitForRequest(r -> r.method().equals("PUT") && r.url().endsWith("/rest/configuration"),
                () -> button(configuration, "Save").click());
            assertTrue(update.postData(), Pattern.compile("\"id\":\\d+").matcher(update.postData()).find());
            reloadedWith(page, "Component configuration saved.");
            assertThat(configuration.getByLabel("maxEagerCallbacks", EXACT)).hasValue("4");
            assertThat(configuration.locator(".storage-badge")).hasText("stored");
        }
        finally
        {
            button(configuration, "Delete stored configuration").click();
            reloadedWith(page, "Component configuration deleted: the default is shown.");
            assertThat(configuration.locator(".storage-badge")).hasText("not stored");
        }
    }

    private static Locator group(Locator scope, String name)
    {
        return scope.getByRole(AriaRole.GROUP, new Locator.GetByRoleOptions().setName(name).setExact(true));
    }

    private static Locator input(Locator scope, String label)
    {
        return scope.getByLabel(label, EXACT);
    }

    @Test
    public void list_and_map_parameters_are_edited_as_rows_and_saved_as_text()
    {
        Page page = openElement(OPERATOR, CONSUMER);
        page.onDialog(dialog -> dialog.accept());
        Locator configuration = section(page, "Component configuration");
        Locator list = group(configuration, "cronExpressions");
        Locator map = group(configuration, "passthroughProperties");
        try
        {
            assertThat(list).containsText("No items.");
            assertThat(map).containsText("No entries.");

            button(list, "Add item").click();
            input(list, "cronExpressions item 1").fill("0 0 1 * * ?");
            button(list, "Add item").click();
            input(list, "cronExpressions item 2").fill("0 0 2 * * ?");
            button(list, "Add item").click();
            input(list, "cronExpressions item 3").fill("0 0 3 * * ?");
            button(list, "Remove cronExpressions item 2").click();
            assertThat(input(list, "cronExpressions item 2")).hasValue("0 0 3 * * ?");

            button(map, "Add entry").click();
            input(map, "passthroughProperties key 1").fill("region");
            input(map, "passthroughProperties value 1").fill("emea");
            button(map, "Add entry").click();
            input(map, "passthroughProperties key 2").fill("retries");
            input(map, "passthroughProperties value 2").fill("3");

            Request request = page.waitForRequest(r -> r.method().equals("PUT") && r.url().endsWith("/rest/configuration"),
                () -> button(configuration, "Save").click());
            assertTrue(request.postData(), request.postData().contains("\"value\":[\"0 0 1 * * ?\",\"0 0 3 * * ?\"]"));
            assertTrue(request.postData(), request.postData().contains("\"value\":{\"region\":\"emea\",\"retries\":\"3\"}"));
            reloadedWith(page, "Component configuration saved.");

            assertThat(list.locator("input")).hasCount(2);
            assertThat(input(list, "cronExpressions item 1")).hasValue("0 0 1 * * ?");
            assertThat(input(list, "cronExpressions item 2")).hasValue("0 0 3 * * ?");
            assertThat(input(map, "passthroughProperties key 1")).hasValue("region");
            assertThat(input(map, "passthroughProperties value 1")).hasValue("emea");
            assertThat(input(map, "passthroughProperties key 2")).hasValue("retries");
            assertThat(input(map, "passthroughProperties value 2")).hasValue("3");
        }
        finally
        {
            button(configuration, "Delete stored configuration").click();
            reloadedWith(page, "Component configuration deleted: the default is shown.");
        }
    }

    @Test
    public void empty_list_items_and_repeated_map_keys_are_marked_and_not_sent()
    {
        Page page = openElement(OPERATOR, CONSUMER);
        Locator configuration = section(page, "Component configuration");
        Locator list = group(configuration, "cronExpressions");
        Locator map = group(configuration, "passthroughProperties");
        List<String> puts = new java.util.ArrayList<>();
        page.onRequest(r -> { if (r.method().equals("PUT")) puts.add(r.url()); });

        button(list, "Add item").click();
        button(map, "Add entry").click();
        input(map, "passthroughProperties key 1").fill("region");
        button(map, "Add entry").click();
        input(map, "passthroughProperties key 2").fill("region");
        configuration.getByLabel("maxEagerCallbacks", EXACT).fill("1.5");
        button(configuration, "Save").click();

        assertThat(page.locator("#error-banner")).containsText("3 fields need correcting");
        assertThat(input(list, "cronExpressions item 1")).hasAttribute("aria-invalid", "true");
        assertThat(list).containsText("cronExpressions item 1 is empty: fill it in or remove it.");
        assertThat(input(map, "passthroughProperties key 2")).hasAttribute("aria-invalid", "true");
        assertThat(map).containsText("passthroughProperties has the key \"region\" more than once.");
        assertThat(configuration.getByLabel("maxEagerCallbacks", EXACT)).hasAttribute("aria-invalid", "true");
        assertThat(input(list, "cronExpressions item 1")).isFocused();
        assertEquals(List.of(), puts);

        input(list, "cronExpressions item 1").fill("0 0 1 * * ?");
        input(map, "passthroughProperties key 2").fill("country");
        configuration.getByLabel("maxEagerCallbacks", EXACT).fill("1");
        assertThat(page.locator("#error-banner")).isVisible();
        page.onDialog(dialog -> dialog.accept());
        button(configuration, "Save").click();
        reloadedWith(page, "Component configuration saved.");
        assertThat(page.locator("#error-banner")).isHidden();
        button(configuration, "Delete stored configuration").click();
        reloadedWith(page, "Component configuration deleted: the default is shown.");
    }

    @Test
    public void read_console_user_sees_list_and_map_rows_without_add_or_remove()
    {
        Page page = openElement(VIEWER, CONSUMER);
        Locator configuration = section(page, "Component configuration");
        assertThat(group(configuration, "cronExpressions")).isVisible();
        assertThat(group(configuration, "cronExpressions").locator("button")).hasCount(0);
        assertThat(group(configuration, "passthroughProperties").locator("button")).hasCount(0);
    }

    // ---- wiretap triggers ----

    @Test
    public void write_console_user_adds_each_of_the_four_triggers_once_and_deletes_them()
    {
        Page page = openElement(OPERATOR, PRODUCER);
        page.onDialog(dialog -> dialog.accept());
        Locator triggers = section(page, "Wiretap triggers");
        assertThat(triggers.locator("tbody")).containsText("There are no triggers on this component.");
        assertThat(section(page, "Component").locator("dd").last()).hasText("none");
        assertThat(triggers.locator("th")).hasText(new String[] { "Location", "Type", "Time to live", "Actions" });
        assertThat(triggers.getByRole(AriaRole.GROUP, new Locator.GetByRoleOptions().setName("Add a trigger"))
            .locator("button")).hasText(new String[] { "Add log before", "Add log after", "Add wiretap before", "Add wiretap after" });
        List<String> bodies = new java.util.ArrayList<>();
        page.onRequest(r -> { if (r.method().equals("PUT")) bodies.add(r.postData()); });

        button(triggers, "Add wiretap after").click();
        reloadedWith(page, "Wiretap after " + PRODUCER + " created.");
        assertThat(button(triggers, "Add wiretap after")).hasCount(0);
        assertThat(triggers.getByRole(AriaRole.GROUP, new Locator.GetByRoleOptions().setName("Add a trigger"))
            .locator("button")).hasText(new String[] { "Add log before", "Add log after", "Add wiretap before" });
        button(triggers, "Add log before").click();
        reloadedWith(page, "Log before " + PRODUCER + " created.");
        button(triggers, "Add log after").click();
        reloadedWith(page, "Log after " + PRODUCER + " created.");
        button(triggers, "Add wiretap before").click();
        reloadedWith(page, "Wiretap before " + PRODUCER + " created.");

        assertTrue(bodies.get(0), bodies.get(0).contains("\"relationship\":\"after\",\"jobType\":\"wiretapJob\",\"timeToLive\":\"720\""));
        assertTrue(bodies.get(1), bodies.get(1).contains("\"relationship\":\"before\",\"jobType\":\"loggingJob\",\"timeToLive\":null"));
        assertThat(triggers.locator("tbody tr td:nth-child(1)")).hasText(new String[] {
            "Before the component", "After the component", "Before the component", "After the component" });
        assertThat(triggers.locator("tbody tr td:nth-child(2)")).hasText(new String[] {
            "Log: writes events to the log", "Log: writes events to the log", "Wiretap: stores events", "Wiretap: stores events" });
        assertThat(triggers.locator("tbody tr td:nth-child(3)")).hasText(new String[] { "", "", "720 min", "720 min" });
        assertThat(triggers.getByRole(AriaRole.GROUP, new Locator.GetByRoleOptions().setName("Add a trigger"))).hasCount(0);
        assertThat(triggers).containsText("All four triggers are set up on this component.");
        assertThat(section(page, "Component").locator("dd").last())
            .hasText(Pattern.compile("before: log\\s*after: log\\s*before: wiretap\\s*after: wiretap"));

        page.navigate(browser.module().url("flows?flow=" + encode(FLOW)));
        waitUntilLoaded(page);
        Locator producerRow = page.locator("#flow-elements tbody tr").nth(1);
        assertThat(producerRow.locator("td:nth-child(5)")).containsText("after: wiretap");
        assertThat(producerRow.locator("td:nth-child(5)")).containsText("before: log");
        page.goBack();
        waitUntilLoaded(page);

        button(triggers, "Delete wiretap trigger after the component").click();
        reloadedWith(page, "Trigger deleted.");
        assertThat(triggers.locator("tbody tr")).hasCount(3);
        assertThat(button(triggers, "Add wiretap after")).isVisible();
        assertThat(triggers.locator(".add-triggers button")).hasCount(1);
        for (int i = 0; i < 3; i++)
        {
            deleteFirstTrigger(page);
        }
        assertThat(triggers.locator("tbody")).containsText("There are no triggers on this component.");
    }

    @Test
    public void cancelling_the_confirmation_keeps_the_trigger()
    {
        Page page = openElement(OPERATOR, PRODUCER);
        button(section(page, "Wiretap triggers"), "Add log before").click();
        reloadedWith(page, "Log before " + PRODUCER + " created.");
        page.onceDialog(dialog -> dialog.dismiss());
        section(page, "Wiretap triggers").getByRole(AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName(Pattern.compile("^Delete"))).first().click();
        assertThat(section(page, "Wiretap triggers").locator("tbody tr")).hasCount(1);
        page.onceDialog(dialog -> dialog.accept());
        deleteFirstTrigger(page);
        assertThat(section(page, "Wiretap triggers").locator("tbody")).containsText("There are no triggers on this component.");
    }

    private void deleteFirstTrigger(Page page)
    {
        section(page, "Wiretap triggers").getByRole(AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName(Pattern.compile("^Delete"))).first().click();
        reloadedWith(page, "Trigger deleted.");
    }

    @Test
    public void read_console_user_cannot_create_triggers()
    {
        Page page = openElement(VIEWER, PRODUCER);
        Locator triggers = section(page, "Wiretap triggers");
        assertThat(triggers).isVisible();
        assertThat(triggers.locator("form")).hasCount(0);
        assertThat(triggers.locator("button")).hasCount(0);
    }

    // ---- layout ----

    @Test
    public void narrow_screen_shows_the_whole_header_without_scrolling_sideways()
    {
        Page page = browser.login(OPERATOR);
        page.setViewportSize(390, 800);
        page.navigate(browser.module().url("flows"));
        waitUntilLoaded(page);
        assertThat(page.locator(".console-nav")).isHidden();
        button(page, "Toggle navigation").click();
        for (String link : List.of("Flows", "Wiretap events", "Errors", "Exclusions", "System events", "Scheduler"))
        {
            assertThat(page.locator(".console-nav").getByRole(AriaRole.LINK,
                new Locator.GetByRoleOptions().setName(link))).isInViewport();
        }
        assertThat(button(page, "Log out")).isInViewport();
        Object overflow = page.evaluate("() => document.documentElement.scrollWidth - document.documentElement.clientWidth");
        assertEquals(0, ((Number) overflow).intValue());
    }
}
