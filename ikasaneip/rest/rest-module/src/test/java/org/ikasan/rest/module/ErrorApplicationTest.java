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

import org.ikasan.error.reporting.model.ErrorOccurrenceImpl;
import org.ikasan.model.ArrayListPagedSearchResult;
import org.ikasan.spec.error.reporting.ErrorReportingService;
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
import java.util.Date;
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
 * Tests for the error search and the single error lookup: what they return, including the harvested flag, and
 * who may call them.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { ErrorApplication.class, MockedUserServiceTestConfig.class })
@EnableWebMvc
public class ErrorApplicationTest
{
    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @MockitoBean
    private ErrorReportingService errorReportingService;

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

    private static ErrorOccurrenceImpl error(String moduleName, String uri, boolean harvested)
    {
        ErrorOccurrenceImpl error = new ErrorOccurrenceImpl(moduleName, "testFlow", "testComponent",
            "java.lang.RuntimeException: failed\n\tat Somewhere", "failed", "java.lang.RuntimeException",
            60000L, "payload".getBytes(), "payload");
        error.setUri(uri);
        error.setAction("ExcludeEvent");
        error.setHarvested(harvested);
        error.setHarvestedDateTime(harvested ? 5000L : 0L);
        return error;
    }

    // ---- search ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_can_search_errors_and_sees_whether_they_were_harvested() throws Exception
    {
        Mockito.when(errorReportingService.find(eq(1), eq(50), eq("timestamp"), eq(false), eq("testModule"),
                eq("testFlow"), eq("testComponent"), any(Date.class), any(Date.class)))
            .thenReturn(new ArrayListPagedSearchResult<>(
                List.of(error("testModule", "1001", true), error("testModule", "1002", false)), 50, 52));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/")
            .param("pageNumber", "1").param("pageSize", "50")
            .param("flow", "testFlow").param("componentName", "testComponent")
            .param("fromDateTime", "2026-12-01T00:00:00").param("untilDateTime", "2026-12-02T00:00:00")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("""
            {"resultSize":52,"firstResultIndex":50,"pagedResults":[
              {"uri":"1001","moduleName":"testModule","flowName":"testFlow","flowElementName":"testComponent",
               "errorMessage":"failed","exceptionClass":"java.lang.RuntimeException","action":"ExcludeEvent",
               "eventAsString":"payload","harvested":true,"harvestedDateTime":5000},
              {"uri":"1002","harvested":false,"harvestedDateTime":0}]}""",
            result.getResponse().getContentAsString(), JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_passes_the_dates_as_given() throws Exception
    {
        mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/")
            .param("fromDateTime", "2026-12-01T10:15:30").param("untilDateTime", "2026-12-02T11:00:00")).andReturn();

        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");
        Mockito.verify(errorReportingService).find(0, 20, "timestamp", false, "testModule", null, null,
            format.parse("2026-12-01T10:15:30"), format.parse("2026-12-02T11:00:00"));
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_without_filters_searches_this_module_only() throws Exception
    {
        mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/")).andReturn();

        Mockito.verify(errorReportingService).find(eq(0), eq(20), eq("timestamp"), eq(false), eq("testModule"),
            isNull(), isNull(), isNull(), isNull());
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void search_with_a_badly_formatted_date_is_a_bad_request() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/")
            .param("fromDateTime", "01/12/2026")).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        Mockito.verify(errorReportingService, Mockito.never()).find(anyInt(), anyInt(), anyString(), anyBoolean(),
            any(), any(), any(), any(), any());
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_cannot_search_errors() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.get("/rest/error/"));
        Mockito.verifyNoInteractions(errorReportingService);
    }

    // ---- one error ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_can_get_one_error_with_its_details() throws Exception
    {
        Mockito.when(errorReportingService.find("-1001")).thenReturn(error("testModule", "-1001", true));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/-1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("""
            {"uri":"-1001","moduleName":"testModule","flowName":"testFlow","flowElementName":"testComponent",
             "errorMessage":"failed","errorDetail":"java.lang.RuntimeException: failed\\n\\tat Somewhere",
             "exceptionClass":"java.lang.RuntimeException","action":"ExcludeEvent","eventAsString":"payload",
             "harvested":true,"harvestedDateTime":5000}""",
            result.getResponse().getContentAsString(), JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void missing_error_is_not_found() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertEquals("{\"errorMessage\":\"Error [1001] was not found.\"}", result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void error_of_another_module_is_not_found() throws Exception
    {
        Mockito.when(errorReportingService.find("1001")).thenReturn(error("otherModule", "1001", false));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/1001")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertTrue(result.getResponse().getContentAsString().indexOf("payload") < 0);
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_cannot_get_an_error() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.get("/rest/error/1001"));
        Mockito.verifyNoInteractions(errorReportingService);
    }
    // ---- several errors by uri ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_gets_the_errors_found_in_the_order_asked_without_events() throws Exception
    {
        Mockito.when(errorReportingService.find(List.of("1002", "1001", "1003")))
            .thenReturn(java.util.Map.of("1001", error("testModule", "1001", false),
                "1002", error("testModule", "1002", true)));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/uris")
            .param("uri", "1002", "1001", "1003").accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("""
            [{"uri":"1002","moduleName":"testModule","flowName":"testFlow","flowElementName":"testComponent",
              "errorMessage":"failed","exceptionClass":"java.lang.RuntimeException","action":"ExcludeEvent"},
             {"uri":"1001"}]""",
            result.getResponse().getContentAsString(), JSONCompareMode.STRICT_ORDER);
        String body = result.getResponse().getContentAsString();
        assertTrue(body, body.indexOf("payload") < 0);
        assertTrue(body, body.indexOf("errorDetail") < 0);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void errors_of_another_module_are_left_out() throws Exception
    {
        Mockito.when(errorReportingService.find(List.of("1001", "1002")))
            .thenReturn(java.util.Map.of("1001", error("otherModule", "1001", false),
                "1002", error("testModule", "1002", false)));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/uris")
            .param("uri", "1001", "1002")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("[{\"uri\":\"1002\"}]", result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void no_uris_gives_no_errors_without_a_lookup() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/uris")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("[]", result.getResponse().getContentAsString());
        Mockito.verifyNoInteractions(errorReportingService);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void more_than_a_page_of_uris_is_a_bad_request() throws Exception
    {
        String[] uris = java.util.stream.IntStream.rangeClosed(1, 101).mapToObj(String::valueOf).toArray(String[]::new);

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/error/uris").param("uri", uris)).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        assertEquals("{\"errorMessage\":\"At most 100 uris can be given at once.\"}",
            result.getResponse().getContentAsString());
        Mockito.verifyNoInteractions(errorReportingService);
    }

    @Test
    @WithMockUser(authorities = "UnknownAuthority")
    public void user_without_console_authority_cannot_get_errors_by_uri() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc,
            MockMvcRequestBuilders.get("/rest/error/uris").param("uri", "1001"));
        Mockito.verifyNoInteractions(errorReportingService);
    }
}
