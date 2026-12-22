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

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

/**
 * Accepts the CSRF token in either of the two forms the module hands out.
 * <ul>
 *     <li>Pages written by the module, such as the console and its login page, get a masked token that changes on
 *     every request ({@link XorCsrfTokenRequestAttributeHandler}). The console sends it back in a header and the
 *     login form as a parameter.</li>
 *     <li>The {@code XSRF-TOKEN} cookie holds the token as it is. Swagger UI reads that cookie and sends it back in
 *     the {@code X-CSRF-TOKEN} header, so a user logged in to the console can call the REST API from Swagger UI.</li>
 * </ul>
 * Both forms prove that the request comes from a page of the module: other sites can neither read the module's pages
 * nor its cookies. Every browser request loads the token, so the cookie is always written; requests with an
 * {@code Authorization} header, such as the Dashboard's, do not need it and do not get it.
 */
public class IkasanCsrfTokenRequestHandler implements CsrfTokenRequestHandler
{
    private final XorCsrfTokenRequestAttributeHandler maskedHandler = new XorCsrfTokenRequestAttributeHandler();

    private final CsrfTokenRequestAttributeHandler plainHandler = new CsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken)
    {
        maskedHandler.handle(request, response, csrfToken);
        if (request.getHeader(HttpHeaders.AUTHORIZATION) == null)
        {
            // load the token now, so that the repository writes the cookie that Swagger UI reads
            csrfToken.get();
        }
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken)
    {
        String plainValue = plainHandler.resolveCsrfTokenValue(request, csrfToken);
        if (plainValue != null && equalsConstantTime(plainValue, csrfToken.getToken()))
        {
            return plainValue;
        }
        return maskedHandler.resolveCsrfTokenValue(request, csrfToken);
    }

    private static boolean equalsConstantTime(String first, String second)
    {
        return MessageDigest.isEqual(first.getBytes(StandardCharsets.UTF_8), second.getBytes(StandardCharsets.UTF_8));
    }
}
