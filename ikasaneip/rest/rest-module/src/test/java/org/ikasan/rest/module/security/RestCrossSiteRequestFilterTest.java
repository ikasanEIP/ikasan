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
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.Assert.*;
import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

/**
 * Checks which requests {@link RestCrossSiteRequestFilter} rejects.
 */
public class RestCrossSiteRequestFilterTest
{
    private final RestCrossSiteRequestFilter filter = new RestCrossSiteRequestFilter(pathPattern(WebSecurityConfig.REST_PATHS));

    @Test
    public void form_content_types_are_rejected()
    {
        assertRejected("POST", "/rest/scheduler/standby", "application/x-www-form-urlencoded");
        assertRejected("POST", "/rest/scheduler/standby", "multipart/form-data; boundary=xyz");
        assertRejected("POST", "/rest/scheduler/standby", "text/plain");
    }

    @Test
    public void form_content_types_with_parameters_are_rejected()
    {
        assertRejected("POST", "/rest/scheduler/standby", "application/x-www-form-urlencoded; charset=UTF-8");
        assertRejected("POST", "/rest/scheduler/standby", "text/plain;charset=ISO-8859-1");
    }

    @Test
    public void form_content_types_in_upper_case_are_rejected()
    {
        assertRejected("POST", "/rest/scheduler/standby", "APPLICATION/X-WWW-FORM-URLENCODED");
        assertRejected("POST", "/rest/scheduler/standby", "Text/Plain");
    }

    @Test
    public void json_and_missing_content_type_pass()
    {
        assertPassed("POST", "/rest/scheduler/standby", "application/json");
        assertPassed("POST", "/rest/scheduler/standby", "application/json; charset=UTF-8");
        assertPassed("POST", "/rest/scheduler/standby", null);
        assertPassed("POST", "/rest/scheduler/standby", "  ");
    }

    @Test
    public void unparseable_content_type_passes_to_the_endpoint()
    {
        assertPassed("POST", "/rest/scheduler/standby", "not a media type");
    }

    @Test
    public void other_methods_pass()
    {
        // a cross-site page cannot send these without a CORS preflight
        assertPassed("PUT", "/rest/moduleControl", "text/plain");
        assertPassed("DELETE", "/rest/configuration/id", "application/x-www-form-urlencoded");
        assertPassed("GET", "/rest/scheduler", "text/plain");
    }

    @Test
    public void non_rest_paths_pass()
    {
        // the login form and the console's own forms use form content types and need a CSRF token instead
        assertPassed("POST", "/j_spring_security_check", "application/x-www-form-urlencoded");
        assertPassed("POST", "/modules/viewFlow.htm", "application/x-www-form-urlencoded");
    }

    private void assertRejected(String method, String path, String contentType)
    {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = filter(method, path, contentType, chain);
        assertEquals(method + " " + path + " " + contentType, 415, response.getStatus());
        assertNull("request must not reach the endpoint", chain.getRequest());
    }

    private void assertPassed(String method, String path, String contentType)
    {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = filter(method, path, contentType, chain);
        assertEquals(method + " " + path + " " + contentType, 200, response.getStatus());
        assertNotNull("request must reach the endpoint", chain.getRequest());
    }

    private MockHttpServletResponse filter(String method, String path, String contentType, MockFilterChain chain)
    {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setContentType(contentType);
        MockHttpServletResponse response = new MockHttpServletResponse();
        try
        {
            filter.doFilter(request, response, chain);
        }
        catch (Exception e)
        {
            throw new AssertionError(e);
        }
        return response;
    }
}
