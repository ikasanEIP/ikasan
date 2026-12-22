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
package org.ikasan.rest.module;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.Assert.*;

/**
 * Checks what the REST module sets up for Swagger UI: CSRF support on by default and an HTTP Basic security scheme.
 */
public class IkasanSwaggerUiSetupTest
{
    @Test
    public void swagger_ui_csrf_support_is_on_by_default()
    {
        MockEnvironment environment = new MockEnvironment();
        new IkasanSwaggerUiEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
        assertEquals("true", environment.getProperty(IkasanSwaggerUiEnvironmentPostProcessor.SWAGGER_UI_CSRF_ENABLED));
        assertEquals("X-CSRF-TOKEN", environment.getProperty(IkasanSwaggerUiEnvironmentPostProcessor.SWAGGER_UI_CSRF_HEADER_NAME));
    }

    @Test
    public void module_can_turn_swagger_ui_csrf_support_off()
    {
        MockEnvironment environment = new MockEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("module",
            Map.of(IkasanSwaggerUiEnvironmentPostProcessor.SWAGGER_UI_CSRF_ENABLED, "false")));
        new IkasanSwaggerUiEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
        assertEquals("false", environment.getProperty(IkasanSwaggerUiEnvironmentPostProcessor.SWAGGER_UI_CSRF_ENABLED));
    }

    @Test
    public void open_api_declares_http_basic_for_every_endpoint()
    {
        OpenAPI openApi = new OpenAPI();
        new IkasanOpenApiAutoConfiguration().ikasanBasicAuthOpenApiCustomizer().customise(openApi);

        SecurityScheme scheme = openApi.getComponents().getSecuritySchemes().get(IkasanOpenApiAutoConfiguration.BASIC_AUTH);
        assertEquals(SecurityScheme.Type.HTTP, scheme.getType());
        assertEquals("basic", scheme.getScheme());
        assertEquals(1, openApi.getSecurity().size());
        assertTrue(openApi.getSecurity().get(0).containsKey(IkasanOpenApiAutoConfiguration.BASIC_AUTH));
    }
}
