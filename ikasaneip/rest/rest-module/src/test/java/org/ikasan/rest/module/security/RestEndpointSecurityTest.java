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

import org.ikasan.rest.module.ModuleControlApplication;
import org.ikasan.rest.module.ResubmissionApplication;
import org.ikasan.rest.module.SchedulerApplication;
import org.ikasan.rest.module.UserApplication;
import org.ikasan.security.service.authentication.CustomAuthenticationProvider;
import org.ikasan.security.service.authentication.IkasanAuthentication;
import org.ikasan.spec.dashboard.DashboardRestService;
import org.ikasan.spec.hospital.service.HospitalService;
import org.ikasan.spec.module.ModuleActivator;
import org.ikasan.spec.module.ModuleContainer;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.security.service.AuthenticationService;
import org.ikasan.spec.security.service.AuthenticationServiceException;
import org.ikasan.spec.systemevent.SystemEventService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.security.Principal;
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Calls real REST endpoints through the module's security filter chain, logging in through the
 * production {@link CustomAuthenticationProvider}. The endpoints are the kind the new console uses:
 * a POST with no body and a PUT with a JSON body.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { WebSecurityConfig.class, SchedulerApplication.class, ModuleControlApplication.class,
    UserApplication.class, ResubmissionApplication.class, RestEndpointSecurityTest.TestConfig.class })
public class RestEndpointSecurityTest
{
    private static final String USER = "admin";
    private static final String PASSWORD = "secret";
    private static final String READ_ONLY_USER = "reader";
    private static final String WRITE_USER = "operator";
    private static final String STANDBY = "/rest/scheduler/standby";
    private static final String MODULE_CONTROL = "/rest/moduleControl";
    private static final String STOP_FLOW = "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\",\"action\":\"stop\"}";
    private static final String RESUBMISSION = "/rest/resubmission";
    private static final String RESUBMIT_AS_SOMEONE = "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\","
        + "\"errorUri\":\"123\",\"action\":\"resubmit\",\"userName\":\"dashboardUser\"}";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private AuthenticationService authenticationService;

    @MockitoBean
    private Scheduler platformScheduler;

    @MockitoBean
    private ModuleContainer moduleContainer;

    @MockitoBean
    private ModuleService moduleService;

    @MockitoBean
    private ModuleActivator moduleActivator;

    @MockitoBean
    private DashboardRestService moduleMetadataDashboardRestService;

    @MockitoBean
    private HospitalService hospitalService;

    @MockitoBean
    private SystemEventService systemEventService;

    private MockMvc mockMvc;

    @Before
    public void setup() throws Exception
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();

        Mockito.when(authenticationService.login(anyString(), anyString()))
            .thenThrow(new AuthenticationServiceException("bad credentials"));
        Mockito.doReturn(authentication(USER, PASSWORD, "WebServiceAdmin"))
            .when(authenticationService).login(USER, PASSWORD);
        Mockito.doReturn(authentication(READ_ONLY_USER, PASSWORD, "ReadBlueConsole"))
            .when(authenticationService).login(READ_ONLY_USER, PASSWORD);
        Mockito.doReturn(authentication(WRITE_USER, PASSWORD, "WriteBlueConsole"))
            .when(authenticationService).login(WRITE_USER, PASSWORD);
    }

    // ---- POST with no body: scheduler standby ----

    @Test
    public void basic_scheduler_standby_with_no_body_is_allowed() throws Exception
    {
        mockMvc.perform(post(STANDBY).with(httpBasic(USER, PASSWORD))).andExpect(status().isOk());
        Mockito.verify(platformScheduler).standby();
    }

    @Test
    public void session_scheduler_standby_needs_csrf_token() throws Exception
    {
        MockHttpSession session = login();
        mockMvc.perform(post(STANDBY).session(session)).andExpect(status().isForbidden());
        Mockito.verify(platformScheduler, Mockito.never()).standby();

        mockMvc.perform(post(STANDBY).session(session).with(csrf().asHeader())).andExpect(status().isOk());
        Mockito.verify(platformScheduler).standby();
    }

    @Test
    public void scheduler_standby_with_form_content_type_is_rejected() throws Exception
    {
        mockMvc.perform(post(STANDBY).with(httpBasic(USER, PASSWORD))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).content("a=b"))
            .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(post(STANDBY).session(login()).with(csrf().asHeader())
            .contentType(MediaType.TEXT_PLAIN).content("a=b"))
            .andExpect(status().isUnsupportedMediaType());
        Mockito.verify(platformScheduler, Mockito.never()).standby();
    }

    @Test
    public void read_console_user_cannot_put_scheduler_in_standby() throws Exception
    {
        mockMvc.perform(post(STANDBY).with(httpBasic(READ_ONLY_USER, PASSWORD))).andExpect(status().isForbidden());
        mockMvc.perform(post(STANDBY).session(login(READ_ONLY_USER)).with(csrf().asHeader()))
            .andExpect(status().isForbidden());
        Mockito.verify(platformScheduler, Mockito.never()).standby();
    }

    @Test
    public void write_console_user_with_session_can_put_scheduler_in_standby() throws Exception
    {
        mockMvc.perform(post(STANDBY).session(login(WRITE_USER)).with(csrf().asHeader())).andExpect(status().isOk());
        Mockito.verify(platformScheduler).standby();
    }

    @Test
    public void logged_in_user_can_see_own_name_and_authorities_but_not_password() throws Exception
    {
        MvcResult result = mockMvc.perform(get("/rest/user/current").session(login(READ_ONLY_USER)))
            .andExpect(status().isOk())
            .andReturn();
        JSONAssert.assertEquals("{\"username\":\"" + READ_ONLY_USER + "\",\"authorities\":[\"ReadBlueConsole\"]}",
            result.getResponse().getContentAsString(), JSONCompareMode.STRICT);
        assertFalse(result.getResponse().getContentAsString().contains(PASSWORD));
    }

    @Test
    public void read_console_user_with_session_can_read_flow_state() throws Exception
    {
        mockMvc.perform(get(MODULE_CONTROL + "/testModule").session(login(READ_ONLY_USER)))
            .andExpect(status().isNotFound());   // reached the endpoint, which has no such module
        Mockito.verify(moduleService).getModule("testModule");
    }

    // ---- PUT with a JSON body: flow control ----

    @Test
    public void session_flow_change_records_logged_in_user() throws Exception
    {
        mockMvc.perform(put(MODULE_CONTROL).session(login()).with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON).content(STOP_FLOW))
            .andExpect(status().isOk());
        Mockito.verify(moduleService).stopFlow("testModule", "testFlow", USER);
    }

    @Test
    public void session_flow_change_without_csrf_token_is_refused() throws Exception
    {
        mockMvc.perform(put(MODULE_CONTROL).session(login())
            .contentType(MediaType.APPLICATION_JSON).content(STOP_FLOW))
            .andExpect(status().isForbidden());
        Mockito.verifyNoInteractions(moduleService);
    }

    @Test
    public void basic_flow_change_is_allowed() throws Exception
    {
        mockMvc.perform(put(MODULE_CONTROL).with(httpBasic(USER, PASSWORD))
            .contentType(MediaType.APPLICATION_JSON).content(STOP_FLOW))
            .andExpect(status().isOk());
        Mockito.verify(moduleService).stopFlow("testModule", "testFlow", USER);
    }

    // ---- PUT with a JSON body naming a user: resubmission ----

    @Test
    public void session_resubmission_records_logged_in_user_not_the_one_in_the_body() throws Exception
    {
        mockMvc.perform(put(RESUBMISSION).session(login(WRITE_USER)).with(csrf().asHeader())
            .contentType(MediaType.APPLICATION_JSON).content(RESUBMIT_AS_SOMEONE))
            .andExpect(status().isOk());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "123", WRITE_USER);
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:123",
            "Resubmitting Exclusion", WRITE_USER);
    }

    @Test
    public void basic_resubmission_records_user_in_the_body() throws Exception
    {
        mockMvc.perform(put(RESUBMISSION).with(httpBasic(USER, PASSWORD))
            .contentType(MediaType.APPLICATION_JSON).content(RESUBMIT_AS_SOMEONE))
            .andExpect(status().isOk());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "123", "dashboardUser");
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:123",
            "Resubmitting Exclusion", "dashboardUser");
    }

    // ---- login through the production provider ----

    @Test
    public void login_through_production_provider_does_not_keep_password() throws Exception
    {
        MockHttpSession session = login();
        Mockito.verify(authenticationService).login(USER, PASSWORD);

        SecurityContext context = (SecurityContext) session
            .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertTrue(context.getAuthentication() instanceof IkasanAuthentication);
        assertEquals(USER, context.getAuthentication().getName());
        assertNull(context.getAuthentication().getCredentials());
    }

    @Test
    public void login_with_wrong_password_is_refused() throws Exception
    {
        mockMvc.perform(post("/j_spring_security_check")
                .param("j_username", USER).param("j_password", "wrong").with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?error"));
    }

    private MockHttpSession login() throws Exception
    {
        return login(USER);
    }

    private MockHttpSession login(String user) throws Exception
    {
        MvcResult result = mockMvc.perform(post("/j_spring_security_check")
                .param("j_username", user).param("j_password", PASSWORD).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/modules"))
            .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    /** What the production {@code LocalAuthenticationProvider} returns: the user as principal, plus the password. */
    private static Authentication authentication(String username, String password, String authority)
    {
        return new IkasanAuthentication(true, new TestUser(username),
            List.of(new SimpleGrantedAuthority(authority)), password, 0L);
    }

    /** Like the security module's users, whose {@code toString} is the user name. */
    private record TestUser(String name) implements Principal
    {
        @Override
        public String getName() { return name; }

        @Override
        public String toString() { return name; }
    }

    @TestConfiguration
    static class TestConfig
    {
        @Bean
        public AuthenticationProvider ikasanAuthenticationProvider(AuthenticationService authenticationService)
        {
            return new CustomAuthenticationProvider(authenticationService);
        }
    }
}
