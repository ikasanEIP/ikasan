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

import jakarta.servlet.http.HttpServletRequest;
import org.ikasan.spec.module.Module;
import org.ikasan.spec.module.ModuleService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Serves the console's page shells. The pages load their data from {@code /rest/**} in the browser.
 */
@Controller
public class ConsoleController
{
    private final ObjectProvider<ModuleService> moduleService;

    private final String apiDocumentationPath;

    /**
     * @param moduleService the module's service, for its name
     * @param apiDocumentationPath the address of the REST API's Swagger UI page, or null when the module has none
     */
    public ConsoleController(ObjectProvider<ModuleService> moduleService, String apiDocumentationPath)
    {
        this.moduleService = moduleService;
        this.apiDocumentationPath = apiDocumentationPath;
    }

    /**
     * Adds what every page needs. Reading the CSRF token here, before the page is written, makes sure it is
     * stored in the session while a session can still be created.
     */
    @ModelAttribute
    public void addCommonAttributes(HttpServletRequest request, Model model)
    {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null)
        {
            model.addAttribute("csrfToken", csrfToken.getToken());
            model.addAttribute("csrfHeaderName", csrfToken.getHeaderName());
            model.addAttribute("csrfParameterName", csrfToken.getParameterName());
        }
        model.addAttribute("moduleName", moduleName());
        model.addAttribute("pages", ConsolePage.PAGES);
        model.addAttribute("apiDocumentationPath", apiDocumentationPath);
    }

    @GetMapping("/login")
    public String login()
    {
        return "console/login";
    }

    @GetMapping(ConsolePage.PATHS)
    public String page(@PathVariable("pageId") String pageId, Model model)
    {
        ConsolePage page = ConsolePage.find(pageId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("page", page);
        return "console/page";
    }

    private String moduleName()
    {
        ModuleService service = moduleService.getIfAvailable();
        if (service == null)
        {
            return null;
        }
        List<Module> modules = service.getModules();
        return modules == null || modules.isEmpty() ? null : modules.get(0).getName();
    }
}
