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

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Turns on Swagger UI's CSRF support unless the module sets {@value #SWAGGER_UI_CSRF_ENABLED} itself.
 * Swagger UI then reads the CSRF token from the {@code XSRF-TOKEN} cookie and sends it in the
 * {@value #CSRF_HEADER} header with requests that change state, so a user logged in to the console can call the
 * REST API from Swagger UI.
 * <p>
 * The default is added as the last property source, so any property the module sets wins.
 */
public class IkasanSwaggerUiEnvironmentPostProcessor implements EnvironmentPostProcessor
{
    static final String SWAGGER_UI_CSRF_ENABLED = "springdoc.swagger-ui.csrf.enabled";

    static final String SWAGGER_UI_CSRF_HEADER_NAME = "springdoc.swagger-ui.csrf.header-name";

    /** The header the module reads the CSRF token from; Swagger UI's own default is {@code X-XSRF-TOKEN}. */
    static final String CSRF_HEADER = "X-CSRF-TOKEN";

    static final String PROPERTY_SOURCE_NAME = "ikasanSwaggerUiDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application)
    {
        if (!environment.getPropertySources().contains(PROPERTY_SOURCE_NAME))
        {
            environment.getPropertySources().addLast(
                new MapPropertySource(PROPERTY_SOURCE_NAME, Map.of(SWAGGER_UI_CSRF_ENABLED, "true", SWAGGER_UI_CSRF_HEADER_NAME, CSRF_HEADER)));
        }
    }
}
