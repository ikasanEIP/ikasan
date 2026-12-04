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
import org.junit.Rule;
import org.junit.Test;

import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;
import static org.junit.Assert.*;

/**
 * The Modules page: flows and their state, flow control, startup type, configuration and wiretap triggers, for each
 * role. The test module is shared by all tests, so a test that changes something puts it back.
 */
public class ModulesPageTest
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
        page.navigate(browser.module().url("console/modules" + query));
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
        assertThat(page.locator("#flows th")).hasText(new String[] { "Flow", "Consumer", "State", "Startup" });
    }

    @Test
    public void write_console_user_starts_pauses_resumes_and_stops_a_flow()
    {
        Page page = open(OPERATOR, "");
        Locator state = flowRow(page).locator(".state");
        try
        {
            assertThat(button(flowRow(page), "Pause")).hasCount(0);
            button(flowRow(page), "Start").click();
            assertThat(state).hasText("running");
            button(flowRow(page), "Pause").click();
            assertThat(state).hasText("paused");
            button(flowRow(page), "Resume").click();
            assertThat(state).hasText("running");
            button(flowRow(page), "Stop").click();
            assertThat(state).hasText("stopped");
            button(flowRow(page), "Start paused").click();
            assertThat(state).hasText("paused");
        }
        finally
        {
            page.evaluate("async () => { const api = await import('../console/assets/js/api.js'); "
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
        assertThat(page.locator(".breadcrumbs")).containsText("Modules");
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
            new String[] { "Step", "Component", "Type", "Implementation", "Next", "Own configuration" });
        assertThat(page.locator("#flow-elements tbody tr td:first-child")).hasText(new String[] { "1", "2", "3", "4", "5", "6" });
        assertThat(page.locator("#flow-elements tbody tr td:nth-child(2)")).hasText(new String[] {
            "Order Consumer", "Order Filter", CONVERTER, "Order Router", "Large Order Producer", "Small Order Producer" });
        assertThat(page.locator("#flow-elements tbody tr td:nth-child(3)")).hasText(new String[] {
            "Consumer", "Filter", "Converter", "SingleRecipientRouter", "Producer", "Producer" });
        assertThat(page.locator("#flow-elements tbody tr td:nth-child(4)")).hasText(new String[] {
            "ScheduledConsumer", "lambda", "OrderConverter", "lambda", "DevNull", "DevNull" });
        Locator router = page.locator("#flow-elements tbody tr").nth(3);
        assertThat(router.locator("td:nth-child(5)")).containsText("large: Large Order Producer");
        assertThat(router.locator("td:nth-child(5)")).containsText("Small Order Producer");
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
        Locator invoker = section(page, "Invoker configuration");
        try
        {
            assertThat(configuration.getByLabel("currency", EXACT)).hasValue("GBP");
            configuration.getByLabel("currency", EXACT).fill("EUR");
            configuration.getByLabel("largeOrderThreshold", EXACT).fill("5000");
            button(configuration, "Save").click();
            assertThat(configuration.locator(".form-status")).hasText("Saved.");

            invoker.getByLabel("captureMetrics", EXACT).check();
            invoker.getByLabel("snapEvent", EXACT).check();
            button(invoker, "Save").click();
            assertThat(invoker.locator(".form-status")).hasText("Saved.");

            page.reload();
            waitUntilLoaded(page);
            configuration = section(page, "Component configuration");
            invoker = section(page, "Invoker configuration");
            assertThat(configuration.getByLabel("currency", EXACT)).hasValue("EUR");
            assertThat(configuration.getByLabel("largeOrderThreshold", EXACT)).hasValue("5000");
            assertThat(invoker.getByLabel("captureMetrics", EXACT)).isChecked();
            assertThat(invoker.getByLabel("snapEvent", EXACT)).isChecked();
            assertThat(invoker.getByLabel("dynamicConfiguration", EXACT)).not().isChecked();
        }
        finally
        {
            button(configuration, "Delete stored configuration").click();
            assertThat(configuration.locator(".form-status")).hasText("Deleted.");
            button(invoker, "Delete stored configuration").click();
            assertThat(invoker.locator(".form-status")).hasText("Deleted.");
        }
    }

    @Test
    public void read_console_user_sees_the_startup_type_but_cannot_change_it()
    {
        Page page = openFlow(VIEWER);
        assertThat(section(page, "Flow")).containsText("Startup type");
        assertThat(section(page, "Flow")).containsText("manual");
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
            page.locator("#startup-type").selectOption("DISABLED");
            page.locator("#startup-comment").fill("");
            button(page, "Save").first().click();
            assertThat(page.locator("#error-banner")).containsText("Comment must be provided");

            page.locator("#startup-comment").fill("Off for the browser test");
            button(page, "Save").first().click();
            assertThat(section(page, "Flow").locator(".form-status")).hasText("Saved.");

            page.reload();
            waitUntilLoaded(page);
            assertThat(page.locator("#startup-type")).hasValue("DISABLED");
            assertThat(page.locator("#startup-comment")).hasValue("Off for the browser test");
            page.navigate(browser.module().url("console/modules"));
            waitUntilLoaded(page);
            assertThat(flowRow(page)).containsText("disabled");
        }
        finally
        {
            page.evaluate("async () => { const api = await import('../console/assets/js/api.js'); "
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
        assertThat(section(page, "Invoker configuration").getByLabel("captureMetrics", EXACT)).isVisible();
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
            configuration.getByLabel("cronExpression", EXACT).fill("0 0 0 1 2 ?");
            configuration.getByLabel("eager", EXACT).check();
            configuration.getByLabel("maxEagerCallbacks", EXACT).fill("3");
            button(configuration, "Save").click();
            assertThat(configuration.locator(".form-status")).hasText("Saved.");

            page.reload();
            waitUntilLoaded(page);
            configuration = section(page, "Component configuration");
            assertThat(configuration.getByLabel("cronExpression", EXACT)).hasValue("0 0 0 1 2 ?");
            assertThat(configuration.getByLabel("eager", EXACT)).isChecked();
            assertThat(configuration.getByLabel("maxEagerCallbacks", EXACT)).hasValue("3");
        }
        finally
        {
            button(configuration, "Delete stored configuration").click();
            assertThat(configuration.locator(".form-status")).hasText("Deleted.");
        }
    }

    @Test
    public void invalid_json_in_a_list_parameter_is_not_saved()
    {
        Page page = openElement(OPERATOR, CONSUMER);
        Locator configuration = section(page, "Component configuration");
        configuration.getByLabel("cronExpressions", EXACT).fill("not json");
        button(configuration, "Save").click();
        assertThat(page.locator("#error-banner")).hasText("cronExpressions is not valid JSON.");
        assertThat(configuration.locator(".form-status")).hasText("");
    }

    // ---- wiretap triggers ----

    @Test
    public void write_console_user_creates_and_deletes_wiretap_triggers()
    {
        Page page = openElement(OPERATOR, PRODUCER);
        Locator triggers = section(page, "Wiretap triggers");
        assertThat(triggers.locator("tbody")).containsText("There are no triggers on this component.");

        page.locator("#trigger-relationship").selectOption("after");
        page.locator("#trigger-ttl").fill("15");
        button(triggers, "Create trigger").click();
        waitUntilLoaded(page);
        triggers = section(page, "Wiretap triggers");
        assertThat(triggers.locator("tbody tr")).hasCount(1);
        assertThat(triggers.locator("tbody tr")).containsText(Pattern.compile("after\\s*Wiretap\\s*15 min"));

        page.locator("#trigger-job").selectOption("loggingJob");
        assertThat(page.locator("#trigger-ttl")).isHidden();
        button(triggers, "Create trigger").click();
        waitUntilLoaded(page);
        triggers = section(page, "Wiretap triggers");
        assertThat(triggers.locator("tbody tr")).hasCount(2);
        assertThat(triggers.locator("tbody tr").nth(1)).containsText("LogWiretap");

        deleteFirstTrigger(page);
        assertThat(section(page, "Wiretap triggers").locator("tbody tr")).hasCount(1);
        deleteFirstTrigger(page);
        triggers = section(page, "Wiretap triggers");
        assertThat(triggers.locator("tbody")).containsText("There are no triggers on this component.");
    }

    private void deleteFirstTrigger(Page page)
    {
        section(page, "Wiretap triggers").getByRole(AriaRole.BUTTON,
            new Locator.GetByRoleOptions().setName(Pattern.compile("^Delete"))).first().click();
        waitUntilLoaded(page);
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
        page.navigate(browser.module().url("console/modules"));
        waitUntilLoaded(page);
        for (String link : List.of("Modules", "Wiretap events", "System events", "Scheduler"))
        {
            assertThat(page.locator(".console-nav").getByRole(AriaRole.LINK,
                new Locator.GetByRoleOptions().setName(link))).isInViewport();
        }
        assertThat(button(page, "Log out")).isInViewport();
        Object overflow = page.evaluate("() => document.documentElement.scrollWidth - document.documentElement.clientWidth");
        assertEquals(0, ((Number) overflow).intValue());
    }
}
