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

import org.ikasan.hospital.model.ExclusionEventActionImpl;
import org.ikasan.model.ArrayListPagedSearchResult;
import org.ikasan.spec.hospital.model.ExclusionEventAction;
import org.ikasan.spec.hospital.service.ExclusionEventActionSearchService;
import org.ikasan.spec.hospital.service.HospitalManagementService;
import org.ikasan.spec.module.Module;
import org.ikasan.spec.module.ModuleService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;

/**
 * Tests for the search of actions taken on exclusions and the lookup of one action: what they return and who may
 * call them.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { ExclusionActionApplication.class, MockedUserServiceTestConfig.class })
@EnableWebMvc
public class ExclusionActionApplicationTest
{
    private static final byte[] EVENT = "payload".getBytes();

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private ExclusionEventActionSearchService<ExclusionEventAction> exclusionEventActionSearchService;

    @MockitoBean
    private HospitalManagementService<ExclusionEventAction, Object> hospitalManagementService;

    @MockitoBean
    private ModuleService moduleService;

    @Before
    public void setUp()
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
        Module module = Mockito.mock(Module.class);
        Mockito.when(module.getName()).thenReturn("testModule");
        Mockito.when(moduleService.getModules()).thenReturn(List.of(module));
    }

    private static ExclusionEventAction action(String moduleName, String errorUri, String action, String actionedBy)
    {
        ExclusionEventAction exclusionEventAction = new ExclusionEventActionImpl(errorUri, actionedBy, action, EVENT,
            moduleName, "testFlow");
        exclusionEventAction.setTimestamp(1000L);
        return exclusionEventAction;
    }

    // ---- search ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_can_search_actions_without_their_events() throws Exception
    {
        Mockito.when(exclusionEventActionSearchService.find(eq(1), eq(50), eq("actionedBy"), eq(true),
                eq("testModule"), eq("testFlow"), eq("re-submitted"), eq("alice"), any(), any()))
            .thenReturn(new ArrayListPagedSearchResult<>(List.of(
                action("testModule", "1001", ExclusionEventActionImpl.RESUBMIT, "alice"),
                action("testModule", "1002", ExclusionEventActionImpl.IGNORED, "bob")), 50, 52));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/")
            .param("pageNumber", "1").param("pageSize", "50").param("orderBy", "actionedBy")
            .param("orderAscending", "true").param("flow", "testFlow").param("action", "re-submitted")
            .param("actionedBy", "alice")
            .param("fromDateTime", "2026-12-01T00:00:00").param("untilDateTime", "2026-12-02T00:00:00")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        String json = result.getResponse().getContentAsString();
        JSONAssert.assertEquals("""
            {"resultSize":52,"firstResultIndex":50,"pagedResults":[
              {"errorUri":"1001","moduleName":"testModule","flowName":"testFlow","action":"re-submitted",
               "actionedBy":"alice","timestamp":1000},
              {"errorUri":"1002","action":"ignored","actionedBy":"bob"}]}""",
            json, JSONCompareMode.LENIENT);
        assertTrue("the search leaves the events out: " + json, json.indexOf("\"event\"") < 0);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_without_filters_searches_this_module_newest_first() throws Exception
    {
        Mockito.when(exclusionEventActionSearchService.find(anyInt(), anyInt(), any(), anyBoolean(), any(), any(),
            any(), any(), any(), any())).thenReturn(new ArrayListPagedSearchResult<>(List.of(), 0, 0));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(exclusionEventActionSearchService).find(eq(0), eq(20), eq("timestamp"), eq(false),
            eq("testModule"), isNull(), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_passes_the_dates_as_given() throws Exception
    {
        Mockito.when(exclusionEventActionSearchService.find(anyInt(), anyInt(), any(), anyBoolean(), any(), any(),
            any(), any(), any(), any())).thenReturn(new ArrayListPagedSearchResult<>(List.of(), 0, 0));

        mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/")
            .param("fromDateTime", "2026-12-01T10:15:30").param("untilDateTime", "2026-12-02T11:00:00")).andReturn();

        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");
        Mockito.verify(exclusionEventActionSearchService).find(0, 20, "timestamp", false, "testModule", null, null,
            null, format.parse("2026-12-01T10:15:30"), format.parse("2026-12-02T11:00:00"));
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_with_a_badly_formatted_date_is_a_bad_request() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/")
            .param("fromDateTime", "01/12/2026")).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        Mockito.verifyNoInteractions(exclusionEventActionSearchService);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_ordered_by_an_unknown_property_is_a_bad_request() throws Exception
    {
        Mockito.when(exclusionEventActionSearchService.find(anyInt(), anyInt(), eq("event"), anyBoolean(), any(),
                any(), any(), any(), any(), any()))
            .thenThrow(new IllegalArgumentException("Actions cannot be ordered by [event]"));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/")
            .param("orderBy", "event")).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        assertEquals("{\"errorMessage\":\"Actions cannot be ordered by [event]\"}",
            result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_cannot_search_actions() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.get("/rest/exclusion/action/"));
        Mockito.verifyNoInteractions(exclusionEventActionSearchService);
    }

    // ---- one action ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_can_get_the_action_on_one_exclusion_with_its_event() throws Exception
    {
        Mockito.when(hospitalManagementService.getExclusionEventActionByErrorUri("-1001"))
            .thenReturn(action("testModule", "-1001", ExclusionEventActionImpl.IGNORED, "bob"));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/-1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("""
            {"errorUri":"-1001","moduleName":"testModule","flowName":"testFlow","action":"ignored",
             "actionedBy":"bob","timestamp":1000,"event":"%s"}""".formatted(Base64.getEncoder().encodeToString(EVENT)),
            result.getResponse().getContentAsString(), JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void missing_action_is_not_found() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertEquals("{\"errorMessage\":\"Action on exclusion [1001] was not found.\"}",
            result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void action_of_another_module_is_not_found() throws Exception
    {
        Mockito.when(hospitalManagementService.getExclusionEventActionByErrorUri("1001"))
            .thenReturn(action("otherModule", "1001", ExclusionEventActionImpl.IGNORED, "bob"));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/exclusion/action/1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertTrue(result.getResponse().getContentAsString().indexOf("bob") < 0);
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_cannot_get_an_action() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.get("/rest/exclusion/action/1001"));
        Mockito.verifyNoInteractions(hospitalManagementService);
    }
}
