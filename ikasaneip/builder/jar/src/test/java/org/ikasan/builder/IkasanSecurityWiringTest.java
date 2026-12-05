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
package org.ikasan.builder;

import org.ikasan.security.service.authentication.CustomAuthenticationProvider;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.util.TestSocketUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.Assert.*;

/**
 * Starts a module with the full Ikasan configuration and checks that the shared security configuration,
 * which lives in the rest-module, is wired in: one filter chain, the module's authentication provider,
 * the transaction advice for the authentication provider, and the chain applied to real HTTP requests,
 * with users from the module database.
 */
public class IkasanSecurityWiringTest
{
    private static IkasanApplication ikasanApplication;

    private static int port;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeClass
    public static void startModule()
    {
        port = TestSocketUtils.findAvailableTcpPort();
        String[] args = { "--server.port=" + port,
            "--server.address=127.0.0.1",
            "--spring.liquibase.change-log=classpath:db-changelog.xml",
            "--server.tomcat.additional-tld-skip-patterns=xercesImpl.jar,xml-apis.jar,serializer.jar",
            """
            --spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration\
            ,org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration\
            ,org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration\
            ,me.snowdrop.boot.narayana.autoconfigure.NarayanaConfiguration\
            ,org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration\
            ,org.ikasan.backup.IkasanBackupAutoConfiguration\
            """
        };
        ikasanApplication = IkasanApplicationFactory.getIkasanApplication(args);
    }

    @AfterClass
    public static void stopModule()
    {
        ikasanApplication.close();
    }

    @Test
    public void module_has_one_security_filter_chain()
    {
        // getBean by type fails if a second chain, for example from the web console jar, is added
        assertNotNull(ikasanApplication.getBean(SecurityFilterChain.class));
    }

    @Test
    public void module_authentication_provider_is_transactional()
    {
        AuthenticationProvider provider = ikasanApplication.getBean("ikasanAuthenticationProvider", AuthenticationProvider.class);
        assertEquals(CustomAuthenticationProvider.class, AopUtils.getTargetClass(provider));
        assertTrue("security-service-boot-conf.xml advice must apply", AopUtils.isAopProxy(provider));
    }

    @Test
    public void rest_request_with_module_user_is_allowed() throws Exception
    {
        HttpResponse<String> response = get("/rest/module/version/info", "Authorization", basic("admin", "admin"));
        // the request reaches the endpoint, which answers 404 because this test module has no build-info
        assertEquals(404, response.statusCode());
        assertTrue(response.body(), response.body().contains("Spring build properties are not available"));
    }

    @Test
    public void rest_request_with_wrong_password_is_challenged() throws Exception
    {
        HttpResponse<String> response = get("/rest/module/version/info", "Authorization", basic("admin", "wrong"));
        assertEquals(401, response.statusCode());
        assertTrue(response.headers().firstValue("WWW-Authenticate").isPresent());
    }

    @Test
    public void anonymous_console_request_to_rest_is_not_challenged() throws Exception
    {
        HttpResponse<String> response = get("/rest/module/version/info", "X-Requested-With", "XMLHttpRequest");
        assertEquals(401, response.statusCode());
        assertFalse(response.headers().firstValue("WWW-Authenticate").isPresent());
    }

    private HttpResponse<String> get(String path, String headerName, String headerValue) throws Exception
    {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header(headerName, headerValue)
            .GET()
            .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String basic(String user, String password)
    {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }
}
