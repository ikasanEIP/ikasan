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

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import org.junit.rules.ExternalResource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * A JUnit rule giving each test a fresh browser context (no cookies) and a page in it.
 * <p>
 * It records every console error and uncaught script error on the page, including Content Security Policy
 * violations, and fails the test if any are left that the test did not expect with {@link #expectConsoleError}.
 * Chromium is shared by all tests and closed when the JVM ends.
 */
public class ConsoleBrowser extends ExternalResource
{
    private static Playwright playwright;

    private static Browser browser;

    private final ConsoleTestModule module = ConsoleTestModule.get();

    private final List<String> errors = new ArrayList<>();

    private final List<Predicate<String>> expectedErrors = new ArrayList<>();

    private BrowserContext context;

    private Page page;

    private static synchronized Browser browser()
    {
        if (browser == null)
        {
            playwright = Playwright.create();
            browser = playwright.chromium().launch();
            Runtime.getRuntime().addShutdownHook(new Thread(playwright::close));
        }
        return browser;
    }

    @Override
    protected void before()
    {
        context = browser().newContext();
        page = context.newPage();
        page.onConsoleMessage(message -> {
            if ("error".equals(message.type()))
            {
                errors.add(message.text());
            }
        });
        page.onPageError(error -> errors.add("uncaught: " + error));
    }

    @Override
    protected void after()
    {
        context.close();
        List<String> unexpected = errors.stream()
            .filter(error -> expectedErrors.stream().noneMatch(expected -> expected.test(error)))
            .toList();
        if (!unexpected.isEmpty())
        {
            throw new AssertionError("Unexpected browser console errors: " + unexpected);
        }
    }

    /** Lets a console error through, for example the browser's log line for a 403 the test asked for. */
    public void expectConsoleError(Predicate<String> error)
    {
        expectedErrors.add(error);
    }

    public Page page()
    {
        return page;
    }

    public BrowserContext context()
    {
        return context;
    }

    public ConsoleTestModule module()
    {
        return module;
    }

    public Page open(String path)
    {
        page.navigate(module.url(path));
        return page;
    }

    /** Logs in with the console's login form and waits until the console has loaded the user. */
    public Page login(ConsoleTestModule.TestUser user)
    {
        return login(user.username(), user.password());
    }

    public Page login(String username, String password)
    {
        open("console/login");
        page.getByLabel("User name").fill(username);
        page.getByLabel("Password").fill(password);
        page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,
            new Page.GetByRoleOptions().setName("Log in")).click();
        page.waitForLoadState();
        if (page.url().contains("/console/login"))
        {
            return page;
        }
        page.waitForSelector("body[data-ready=true]");
        return page;
    }
}
