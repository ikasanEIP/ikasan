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

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Rejects REST POST requests whose content type an HTML form can send:
 * {@code application/x-www-form-urlencoded}, {@code multipart/form-data} and {@code text/plain}.
 * <p>
 * REST requests that carry an {@code Authorization} header do not need a CSRF token. A browser that has
 * cached HTTP Basic credentials for the module adds that header by itself, even to a POST from an HTML
 * form on another site. No REST endpoint accepts these content types, so rejecting them closes that gap.
 * Other methods are not checked: a cross-site page cannot send PUT or DELETE without a CORS preflight,
 * which the module does not allow.
 */
public class RestCrossSiteRequestFilter extends OncePerRequestFilter
{
    private static final List<MediaType> FORM_CONTENT_TYPES = List.of(
        MediaType.APPLICATION_FORM_URLENCODED, MediaType.MULTIPART_FORM_DATA, MediaType.TEXT_PLAIN);

    private final RequestMatcher restRequestMatcher;

    public RestCrossSiteRequestFilter(RequestMatcher restRequestMatcher)
    {
        this.restRequestMatcher = restRequestMatcher;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException
    {
        if ("POST".equals(request.getMethod().toUpperCase(Locale.ROOT))
            && restRequestMatcher.matches(request)
            && isFormContentType(request.getContentType()))
        {
            response.sendError(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(),
                "REST requests cannot use a form content type");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isFormContentType(String contentType)
    {
        if (contentType == null || contentType.isBlank())
        {
            return false;
        }
        try
        {
            MediaType mediaType = MediaType.parseMediaType(contentType);
            return FORM_CONTENT_TYPES.stream().anyMatch(formType -> formType.equalsTypeAndSubtype(mediaType));
        }
        catch (RuntimeException e)
        {
            // an unparseable content type cannot be sent by an HTML form, so let the endpoint reject it
            return false;
        }
    }
}
