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

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { UserApplication.class, MockedUserServiceTestConfig.class })
@EnableWebMvc
public class UserApplicationTest
{
    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Before
    public void setUp()
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    private MvcResult getCurrentUser() throws Exception
    {
        return mockMvc.perform(MockMvcRequestBuilders.get("/rest/user/current")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();
    }

    @Test
    @WithMockUser(username = "viewer", password = "secret", authorities = { "ReadBlueConsole" })
    public void read_console_user_gets_name_and_authorities() throws Exception
    {
        MvcResult result = getCurrentUser();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("{\"username\":\"viewer\",\"authorities\":[\"ReadBlueConsole\"]}",
            result.getResponse().getContentAsString(), JSONCompareMode.STRICT);
    }

    @Test
    @WithMockUser(username = "operator", password = "secret", authorities = { "WriteBlueConsole", "ALL" })
    public void authorities_are_sorted() throws Exception
    {
        JSONAssert.assertEquals("{\"username\":\"operator\",\"authorities\":[\"ALL\",\"WriteBlueConsole\"]}",
            getCurrentUser().getResponse().getContentAsString(), JSONCompareMode.STRICT);
    }

    @Test
    @WithMockUser(username = "viewer", password = "secret", authorities = { "ReadBlueConsole" })
    public void password_is_never_returned() throws Exception
    {
        String body = getCurrentUser().getResponse().getContentAsString();
        assertFalse(body.contains("secret"));
        assertFalse(body.toLowerCase().contains("password"));
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_is_refused() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.get("/rest/user/current"));
    }
}
