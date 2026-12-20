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

import org.ikasan.spec.module.ModuleService;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The browser console, at the root of the module's context path. {@value #ROOT} opens the Flows page.
 * <p>
 * The server renders only the page layout, the login page and the CSRF token. Everything else is read and changed
 * by the browser through the module's {@code /rest/**} API, with the user's login session.
 * <p>
 * Thymeleaf is set up here rather than by Spring Boot, so that it only resolves {@code console/*} views and does not
 * take over the module's own view names.
 * <p>
 * The console's pages are listed in {@link ConsolePage}; its scripts, styles and images are under {@value #ASSET_PATHS}.
 * The addresses of the JSP console it replaced, {@value #OLD_HOME} and {@value #OLD_LOGIN_PAGE}, redirect to the
 * console. Other old {@code .htm} addresses are gone. The Flows page's old address, {@value #OLD_FLOWS_PAGE}, redirects
 * to it with the same query, so that links to a flow or a component still work.
 * <p>
 * The navigation links to the REST API's Swagger UI page, from springdoc, unless {@value #SWAGGER_UI_ENABLED} is
 * {@code false}.
 */
@Configuration
public class ConsoleConfiguration implements WebMvcConfigurer
{
    static final String TEMPLATES = "classpath:/ikasan-console/templates/";

    static final String ASSETS = "classpath:/ikasan-console/assets/";

    static final String ASSET_PATHS = "/assets/**";

    /** Bootstrap, from the org.webjars:bootstrap jar, is served under /assets/vendor/bootstrap/. */
    static final String BOOTSTRAP_PATHS = "/assets/vendor/bootstrap/**";

    static final String ROOT = "/";

    static final String HOME = "/" + ConsolePage.HOME.id();

    static final String LOGIN_PAGE = "/login";

    static final String OLD_HOME = "/home.htm";

    static final String OLD_LOGIN_PAGE = "/login.jsp";

    /** The Flows page was called the Modules page, at this address, until Ikasan 5.2.1. */
    static final String OLD_FLOWS_PAGE = "/modules";

    static final String BOOTSTRAP_POM_PROPERTIES = "META-INF/maven/org.webjars/bootstrap/pom.properties";

    static final String SWAGGER_UI_PATH = "springdoc.swagger-ui.path";

    static final String SWAGGER_UI_ENABLED = "springdoc.swagger-ui.enabled";

    /** springdoc's default for {@value #SWAGGER_UI_PATH}. */
    static final String DEFAULT_SWAGGER_UI_PATH = "/swagger-ui.html";

    @Bean
    public ConsoleController ikasanConsoleController(ObjectProvider<ModuleService> moduleService, Environment environment)
    {
        return new ConsoleController(moduleService, apiDocumentationPath(environment));
    }

    /** The address of the REST API's Swagger UI page, or null when springdoc's Swagger UI is turned off. */
    static String apiDocumentationPath(Environment environment)
    {
        if (!environment.getProperty(SWAGGER_UI_ENABLED, Boolean.class, true))
        {
            return null;
        }
        return environment.getProperty(SWAGGER_UI_PATH, DEFAULT_SWAGGER_UI_PATH);
    }

    @Bean
    public ThymeleafViewResolver ikasanConsoleViewResolver(ApplicationContext applicationContext)
    {
        SpringResourceTemplateResolver templateResolver = new SpringResourceTemplateResolver();
        templateResolver.setApplicationContext(applicationContext);
        templateResolver.setPrefix(TEMPLATES);
        templateResolver.setSuffix(".html");
        templateResolver.setTemplateMode(TemplateMode.HTML);
        templateResolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(templateResolver);
        templateEngine.setEnableSpringELCompiler(true);

        ThymeleafViewResolver viewResolver = new ThymeleafViewResolver();
        viewResolver.setTemplateEngine(templateEngine);
        viewResolver.setViewNames(new String[] { "console/*" });
        viewResolver.setCharacterEncoding("UTF-8");
        viewResolver.setContentType("text/html;charset=UTF-8");
        viewResolver.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return viewResolver;
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry)
    {
        registry.addRedirectViewController(ROOT, HOME);
        registry.addRedirectViewController(OLD_HOME, HOME);
        registry.addRedirectViewController(OLD_LOGIN_PAGE, LOGIN_PAGE);
        registry.addRedirectViewController(OLD_FLOWS_PAGE, HOME).setKeepQueryParams(true);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        registry.addResourceHandler(BOOTSTRAP_PATHS).addResourceLocations(bootstrapLocation());
        registry.addResourceHandler(ASSET_PATHS).addResourceLocations(ASSETS);
    }

    /** Where the Bootstrap webjar keeps its files. The folder is named after the version, which is read from the jar. */
    static String bootstrapLocation()
    {
        Properties properties = new Properties();
        try (InputStream input = ConsoleConfiguration.class.getClassLoader().getResourceAsStream(BOOTSTRAP_POM_PROPERTIES))
        {
            if (input == null)
            {
                throw new IllegalStateException("The console needs org.webjars:bootstrap, which is not on the classpath");
            }
            properties.load(input);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException("Cannot read " + BOOTSTRAP_POM_PROPERTIES, e);
        }
        return "classpath:/META-INF/resources/webjars/bootstrap/" + properties.getProperty("version") + "/";
    }
}
