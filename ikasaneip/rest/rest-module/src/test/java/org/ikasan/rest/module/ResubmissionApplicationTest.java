package org.ikasan.rest.module;

import org.hamcrest.core.IsInstanceOf;
import org.ikasan.rest.module.dto.ResubmissionRequestDto;
import org.ikasan.spec.hospital.service.HospitalService;
import org.ikasan.spec.systemevent.SystemEventService;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.internal.matchers.ThrowableCauseMatcher;
import org.junit.rules.ExpectedException;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.Assert.assertEquals;

@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { ResubmissionApplication.class, MockedUserServiceTestConfig.class })
@EnableWebMvc
public class ResubmissionApplicationTest
{
    @Rule
    public ExpectedException exceptionRule = ExpectedException.none();

    protected MockMvc mockMvc;

    @Autowired
    protected WebApplicationContext webApplicationContext;

    @MockitoBean
    protected HospitalService hospitalService;

    @MockitoBean
    protected SystemEventService systemEventService;

    @Autowired
    protected ResubmissionApplication resubmissionApplication;

    private final JsonMapper mapper = JsonMapper.builder().build();


    @Before
    public void setUp()
    {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    @WithMockUser(authorities = "readonly")
    public void searchWithReadOnlyUser() throws Exception
    {
        exceptionRule.expect(new ThrowableCauseMatcher(new IsInstanceOf(AccessDeniedException.class)));
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/resubmission")
                                                              .content(createResubmissionRequestDto("TEST", "ignore" ))
                                                              .accept(MediaType.APPLICATION_JSON_VALUE)
                                                              .contentType(MediaType.APPLICATION_JSON_VALUE);
        mockMvc.perform(requestBuilder).andReturn();
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void resubmissionPUT_when_actionIgnore() throws Exception
    {


        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/resubmission")
                                                              .content(createResubmissionRequestDto("TEST", "ignore" ))
                                                              .accept(MediaType.APPLICATION_JSON_VALUE)
                                                              .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(hospitalService).ignore(Mockito.eq("testModule"), Mockito.eq("testFlow"),Mockito.eq("TEST"),Mockito.any(String.class));
        Mockito.verify(systemEventService).logSystemEvent(
            Mockito.eq("testModule"),
            Mockito.eq("testModule-testFlow:TEST"),
            Mockito.eq("Ignoring Exclusion"),
            Mockito.anyString()
                                                         );
        Mockito.verifyNoMoreInteractions(hospitalService,systemEventService);

        assertEquals(200, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void resubmissionPUT_when_actionResubmission() throws Exception
    {


        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/resubmission")
                                                              .content(createResubmissionRequestDto("TEST", "resubmit" ))
                                                              .accept(MediaType.APPLICATION_JSON_VALUE)
                                                              .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(hospitalService).resubmit(Mockito.eq("testModule"), Mockito.eq("testFlow"),Mockito.eq("TEST"),Mockito.any(String.class));
        Mockito.verify(systemEventService).logSystemEvent(
            Mockito.eq("testModule"),
            Mockito.eq("testModule-testFlow:TEST"),
            Mockito.eq("Resubmitting Exclusion"),
            Mockito.anyString()
                                                         );
        Mockito.verifyNoMoreInteractions(hospitalService,systemEventService);

        assertEquals(200, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void resubmissionPUT_when_actionNotKnown() throws Exception
    {


        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/resubmission")
                                                              .content(createResubmissionRequestDto("TEST", "NotKnown" ))
                                                              .accept(MediaType.APPLICATION_JSON_VALUE)
                                                              .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito.verifyNoMoreInteractions(hospitalService);

        assertEquals(400, result.getResponse().getStatus());
        assertEquals("{\"errorMessage\":\"Invalid action[NotKnown] allowed values [resubmit|ignore] \"}", result.getResponse().getContentAsString());

    }


    @After
    public void clearLogin()
    {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void resubmit_from_console_session_records_logged_in_user_not_the_one_in_the_body() throws Exception
    {
        MvcResult result = mockMvc.perform(consoleRequest("resubmit", "someoneElse")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "TEST", CONSOLE_USER);
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Resubmitting Exclusion", CONSOLE_USER);
    }

    @Test
    public void ignore_from_console_session_without_user_in_body_records_logged_in_user() throws Exception
    {
        MvcResult result = mockMvc.perform(consoleRequest("ignore", null)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).ignore("testModule", "testFlow", "TEST", CONSOLE_USER);
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Ignoring Exclusion", CONSOLE_USER);
    }

    @Test
    public void resubmit_from_service_account_records_user_in_the_body() throws Exception
    {
        MvcResult result = mockMvc.perform(serviceAccountRequest("resubmit", "dashboardUser")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "TEST", "dashboardUser");
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Resubmitting Exclusion", "dashboardUser");
    }

    @Test
    public void ignore_from_service_account_records_user_in_the_body() throws Exception
    {
        MvcResult result = mockMvc.perform(serviceAccountRequest("ignore", "dashboardUser")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).ignore("testModule", "testFlow", "TEST", "dashboardUser");
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Ignoring Exclusion", "dashboardUser");
    }

    @Test
    public void resubmit_from_service_account_without_user_in_body_records_the_account() throws Exception
    {
        MvcResult result = mockMvc.perform(serviceAccountRequest("resubmit", null)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "TEST", SERVICE_ACCOUNT);
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Resubmitting Exclusion", SERVICE_ACCOUNT);
    }

    @Test
    public void resubmit_from_service_account_with_blank_user_in_body_records_the_account() throws Exception
    {
        MvcResult result = mockMvc.perform(serviceAccountRequest("resubmit", " ")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(hospitalService).resubmit("testModule", "testFlow", "TEST", SERVICE_ACCOUNT);
        Mockito.verify(systemEventService).logSystemEvent("testModule", "testModule-testFlow:TEST",
            "Resubmitting Exclusion", SERVICE_ACCOUNT);
    }

    private static final String CONSOLE_USER = "consoleUser";

    private static final String SERVICE_ACCOUNT = "dashboardServiceAccount";

    /** A request from the console: the form login keeps the security context in the session. */
    private RequestBuilder consoleRequest(String action, String userName)
    {
        SecurityContext context = logIn(CONSOLE_USER);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return MockMvcRequestBuilders.put("/rest/resubmission")
                                     .session(session)
                                     .content(createResubmissionRequestDto("TEST", action, userName))
                                     .accept(MediaType.APPLICATION_JSON_VALUE)
                                     .contentType(MediaType.APPLICATION_JSON_VALUE);
    }

    /** A request from the Dashboard: HTTP Basic through a service account, no session. */
    private RequestBuilder serviceAccountRequest(String action, String userName)
    {
        logIn(SERVICE_ACCOUNT);
        String basic = Base64.getEncoder().encodeToString((SERVICE_ACCOUNT + ":secret").getBytes(StandardCharsets.UTF_8));
        return MockMvcRequestBuilders.put("/rest/resubmission")
                                     .header("Authorization", "Basic " + basic)
                                     .content(createResubmissionRequestDto("TEST", action, userName))
                                     .accept(MediaType.APPLICATION_JSON_VALUE)
                                     .contentType(MediaType.APPLICATION_JSON_VALUE);
    }

    private static SecurityContext logIn(String user)
    {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new TestingAuthenticationToken(user, null, "WebServiceAdmin"));
        SecurityContextHolder.setContext(context);
        return context;
    }

    private String createResubmissionRequestDto(String errorUri,String action)
    {
        return createResubmissionRequestDto(errorUri, action, null);
    }

    private String createResubmissionRequestDto(String errorUri, String action, String userName)
    {
        ResubmissionRequestDto dto = new ResubmissionRequestDto("testModule", "testFlow", errorUri, action);
        dto.setUserName(userName);
        return mapper.writeValueAsString(dto);
    }
}
