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
package org.ikasan.rest.module.security;

import org.junit.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.*;

/**
 * Checks that every REST endpoint in the rest-module has exactly one authorisation level, and pins which endpoints
 * console users can reach. Endpoints not listed here are {@link IkasanAdmin}. Changing a level must be a
 * deliberate change to this test.
 */
public class RestEndpointLevelsTest
{
    private static final Set<String> READ = new TreeSet<>(List.of(
        "GET /rest/configuration/components",
        "GET /rest/configuration/flows",
        "GET /rest/configuration/invokers",
        "GET /rest/configuration/module",
        "GET /rest/configuration/{moduleName}/{flowName}/components",
        "GET /rest/configuration/{moduleName}/{flowName}/flow",
        "GET /rest/configuration/{moduleName}/{flowName}/invokers",
        "GET /rest/configuration/{moduleName}/{flowName}/{componentName}",
        "GET /rest/configuration/{moduleName}/{flowName}/{componentName}/invoker",
        "GET /rest/error/",
        "GET /rest/error/uris", "GET /rest/error/{uri}",
        "GET /rest/exclusion/",
        "GET /rest/exclusion/action/",
        "GET /rest/exclusion/action/{errorUri}",
        "GET /rest/exclusion/{errorUri}",
        "GET /rest/filefilter/",
        "GET /rest/filefilter/search",
        "GET /rest/filter/",
        "GET /rest/filter/search",
        "GET /rest/metadata/flow/{moduleName}/{flowName}",
        "GET /rest/metadata/module/{moduleName}",
        "GET /rest/module/version/info",
        "GET /rest/moduleControl/contextListenersState/{moduleName}/{flowName}",
        "GET /rest/moduleControl/isActivated/{moduleName}",
        "GET /rest/moduleControl/startupMode/{moduleName}/{flowName}",
        "GET /rest/moduleControl/{moduleName}",
        "GET /rest/moduleControl/{moduleName}/{flowName}",
        "GET /rest/scheduler/",
        "GET /rest/scheduler/status",
        "GET /rest/scheduler/{moduleName}/{flowName}/{correlationId}",
        "GET /rest/systemEvent/",
        "GET /rest/user/current",
        "GET /rest/wiretap/",
        "GET /rest/wiretap/event/{identifier}",
        "GET /rest/wiretap/triggers"));

    private static final Set<String> WRITE = new TreeSet<>(List.of(
        "DELETE /rest/configuration/{configurationId}",
        "DELETE /rest/wiretap/trigger/{triggerId}",
        "DELETE /rest/wiretap/trigger/{triggerId}/{user}",
        "POST /rest/scheduler/resume",
        "POST /rest/scheduler/standby",
        "PUT /rest/configuration",
        "PUT /rest/moduleControl",
        "PUT /rest/moduleControl/startupMode",
        "PUT /rest/moduleControl/startupMode/allFlows",
        "PUT /rest/replay",
        "PUT /rest/resubmission",
        "PUT /rest/wiretap/trigger"));

    private static final List<Class<? extends Annotation>> LEVELS = List.of(IkasanRead.class, IkasanWrite.class, IkasanAdmin.class);

    @Test
    public void every_endpoint_has_exactly_one_level() throws Exception
    {
        List<String> problems = new ArrayList<>();
        for (Method method : handlerMethods())
        {
            long levels = LEVELS.stream().filter(method::isAnnotationPresent).count();
            if (levels != 1 || method.isAnnotationPresent(PreAuthorize.class))
            {
                problems.add(method.getDeclaringClass().getSimpleName() + "." + method.getName());
            }
        }
        assertTrue("endpoints without exactly one of @IkasanRead, @IkasanWrite, @IkasanAdmin: " + problems, problems.isEmpty());
    }

    @Test
    public void console_endpoints_have_expected_levels() throws Exception
    {
        assertEquals(String.join("\n", READ), String.join("\n", endpointsWith(IkasanRead.class)));
        assertEquals(String.join("\n", WRITE), String.join("\n", endpointsWith(IkasanWrite.class)));
    }

    @Test
    public void levels_grant_expected_authorities()
    {
        assertEquals("hasAnyAuthority('ALL','WebServiceAdmin','WriteBlueConsole','ReadBlueConsole')", rule(IkasanRead.class));
        assertEquals("hasAnyAuthority('ALL','WebServiceAdmin','WriteBlueConsole')", rule(IkasanWrite.class));
        assertEquals("hasAnyAuthority('ALL','WebServiceAdmin')", rule(IkasanAdmin.class));
    }

    private static String rule(Class<? extends Annotation> level)
    {
        return level.getAnnotation(PreAuthorize.class).value();
    }

    private static Set<String> endpointsWith(Class<? extends Annotation> level) throws Exception
    {
        Set<String> endpoints = new TreeSet<>();
        for (Method method : handlerMethods())
        {
            if (!method.isAnnotationPresent(level))
            {
                continue;
            }
            String base = basePath(method.getDeclaringClass());
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            String[] paths = mapping.path().length == 0 ? new String[] { "" } : mapping.path();
            for (var httpMethod : mapping.method())
            {
                for (String path : paths)
                {
                    endpoints.add(httpMethod + " " + base + path);
                }
            }
        }
        return endpoints;
    }

    private static String basePath(Class<?> type)
    {
        RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
        return classMapping == null || classMapping.path().length == 0 ? "" : classMapping.path()[0];
    }

    private static List<Method> handlerMethods() throws Exception
    {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        List<Method> methods = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("org.ikasan.rest.module"))
        {
            Class<?> type = Class.forName(definition.getBeanClassName());
            if (type.getName().contains("Test"))
            {
                continue;
            }
            if (!basePath(type).startsWith("/rest/"))
            {
                continue;   // for example the error page controller
            }
            for (Method method : type.getDeclaredMethods())
            {
                if (AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class))
                {
                    methods.add(method);
                }
            }
        }
        assertFalse("no REST endpoints found", methods.isEmpty());
        return methods;
    }
}
