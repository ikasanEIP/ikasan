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

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.ikasan.web.console.ui.ConsoleTestModule.*;

/**
 * The Scheduler page. The scheduler is shared by all tests, so a test that puts it in standby resumes it.
 */
public class SchedulerPageTest
{
    @Rule
    public ConsoleBrowser browser = new ConsoleBrowser();

    private Page open(TestUser user)
    {
        Page page = browser.login(user);
        page.navigate(browser.module().url("console/scheduler"));
        waitUntilLoaded(page);
        return page;
    }

    private static void waitUntilLoaded(Page page)
    {
        page.waitForSelector("#page-body[data-loaded=true]");
    }

    private static Locator section(Page page, String name)
    {
        return page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private static Locator button(Page page, String name)
    {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    private static void api(Page page, String call)
    {
        page.evaluate("async () => { const api = await import('./assets/js/api.js'); await api." + call + "; }");
    }

    @Test
    public void read_console_user_sees_the_state_and_triggers_but_no_controls()
    {
        Page page = open(VIEWER);
        assertThat(section(page, "Scheduler").locator(".state")).hasText("running");
        assertThat(section(page, "Scheduler").locator("button")).hasCount(0);
        assertThat(page.locator("#triggers th")).hasText(
            new String[] { "Trigger", "Job", "Schedule", "Next run", "Previous run", "Time zone" });
    }

    @Test
    public void write_console_user_puts_the_scheduler_in_standby_and_resumes_it()
    {
        Page page = open(OPERATOR);
        page.onDialog(dialog -> dialog.accept());
        try
        {
            button(page, "Put scheduler in standby").click();
            waitUntilLoaded(page);
            assertThat(section(page, "Scheduler").locator(".state")).hasText("standby");
            assertThat(section(page, "Scheduler")).containsText("No scheduled job runs");

            button(page, "Resume scheduler").click();
            waitUntilLoaded(page);
            assertThat(section(page, "Scheduler").locator(".state")).hasText("running");
        }
        finally
        {
            api(page, "post('rest/scheduler/resume')");
        }
    }

    @Test
    public void cancelling_standby_changes_nothing()
    {
        Page page = open(OPERATOR);
        page.onDialog(dialog -> dialog.dismiss());
        button(page, "Put scheduler in standby").click();
        assertThat(section(page, "Scheduler").locator(".state")).hasText("running");
    }

    @Test
    public void a_running_scheduled_flow_shows_its_trigger()
    {
        Page page = browser.login(OPERATOR);
        String flow = "{ moduleName: '" + MODULE_NAME + "', flowName: '" + FLOW_NAME + "', action: '%s' }";
        try
        {
            api(page, "put('rest/moduleControl', " + flow.formatted("start") + ")");
            page.navigate(browser.module().url("console/scheduler"));
            waitUntilLoaded(page);
            Locator row = page.locator("#triggers tbody tr", new Page.LocatorOptions().setHasText("uiTestJob"));
            assertThat(row).containsText("0 0 0 1 1 ?");
            assertThat(row).containsText("-01-01 00:00:00");
        }
        finally
        {
            api(page, "put('rest/moduleControl', " + flow.formatted("stop") + ")");
        }
    }
}
