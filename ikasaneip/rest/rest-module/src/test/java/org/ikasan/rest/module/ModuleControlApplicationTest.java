package org.ikasan.rest.module;

import org.hamcrest.core.IsInstanceOf;
import org.ikasan.module.ConfiguredModuleImpl;
import org.ikasan.module.SimpleModule;
import org.ikasan.rest.module.dto.ChangeFlowStartupModeDto;
import org.ikasan.rest.module.dto.ChangeFlowStateDto;
import org.ikasan.rest.module.dto.ModuleActivationDto;
import org.ikasan.rest.module.model.TestFlow;
import org.ikasan.rest.module.util.DateTimeConverter;
import org.ikasan.spec.dashboard.DashboardRestService;
import org.ikasan.spec.flow.Flow;
import org.ikasan.spec.flow.FlowFactory;
import org.ikasan.spec.module.ModuleActivator;
import org.ikasan.spec.module.ModuleService;
import org.ikasan.spec.module.StartupControl;
import org.ikasan.spec.module.StartupType;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.internal.matchers.ThrowableCauseMatcher;
import org.junit.rules.ExpectedException;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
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

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { ModuleControlApplication.class, MockedUserServiceTestConfig.class })
@EnableWebMvc
public class ModuleControlApplicationTest
{
    @Rule
    public ExpectedException exceptionRule = ExpectedException.none();

    protected MockMvc mockMvc;

    @Autowired
    protected WebApplicationContext webApplicationContext;

    @MockitoBean
    protected ModuleService moduleService;

    @MockitoBean
    protected ModuleActivator moduleActivator;

    @MockitoBean
    protected FlowFactory flowFactory;

    @MockitoBean
    private DashboardRestService moduleMetadataDashboardRestService;

    @Autowired
    protected ModuleControlApplication moduleControlApplication;

    private DateTimeConverter dateTimeConverter = new DateTimeConverter();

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
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/testModule")
            .accept(MediaType.APPLICATION_JSON_VALUE);
        mockMvc.perform(requestBuilder).andReturn();
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getModuleFlowStates() throws Exception
    {
        TestFlow flow = new TestFlow("test Flow", "testModule", "stopped");
        flow.setStateChangeTimestamp(1765540800000L);
        SimpleModule module = new SimpleModule("testModule", null, Arrays.asList(flow));
        Mockito
            .when(moduleService.getModule("testModule"))
            .thenReturn(module);
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/testModule")
            .accept(MediaType.APPLICATION_JSON_VALUE);
        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).getModule("testModule");
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"flows\":[{\"name\":\"test Flow\",\"state\":\"stopped\",\"stateChangeTimestamp\":1765540800000}],\"name\":\"testModule\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowState() throws Exception
    {
        TestFlow flow = new TestFlow("test Flow", "testModule", "stopped");
        flow.setStateChangeTimestamp(1765540800000L);
        SimpleModule module = new SimpleModule("testModule", null, Arrays.asList(flow));
        Mockito
            .when(moduleService.getModule("testModule"))
            .thenReturn(module);
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/testModule/test Flow")
            .accept(MediaType.APPLICATION_JSON_VALUE);
        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).getModule("testModule");
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"name\":\"test Flow\",\"state\":\"stopped\",\"stateChangeTimestamp\":1765540800000}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStateWhenFlowDoesntExist() throws Exception
    {
        Flow flow = new TestFlow("test Flow", "testModule", "stopped");
        SimpleModule module = new SimpleModule("testModule", null, Arrays.asList(flow));
        Mockito
            .when(moduleService.getModule("testModule"))
            .thenReturn(module);
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/testModule/nonExistingFlow")
            .accept(MediaType.APPLICATION_JSON_VALUE);
        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).getModule("testModule");
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(404, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"errorMessage\":\"Module [testModule] Flow [nonExistingFlow] not found.\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }


    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStateWhenModuleDoesntExist() throws Exception
    {
        Mockito
            .when(moduleService.getModule("nonExistingModule"))
            .thenReturn(null);
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/nonExistingModule/test Flow")
            .accept(MediaType.APPLICATION_JSON_VALUE);
        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).getModule("nonExistingModule");
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(404, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"errorMessage\":\"Module [nonExistingModule] not found.\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void moduleControl() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl")
            .content(createChangeStateDto("start"))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).startFlow(Mockito.eq("testModule"),Mockito.eq("testFlow"),Mockito.eq("user"));
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(200, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void moduleActivate() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of(module));

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto("activate"))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleActivator).activate(module);
        Mockito.verifyNoMoreInteractions(moduleActivator);
        assertEquals(200, result.getResponse().getStatus());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void moduleDeactivate() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of(module));

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto("deactivate"))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleActivator).deactivate(module);
        Mockito.verifyNoMoreInteractions(moduleActivator);
        assertEquals(200, result.getResponse().getStatus());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void moduleActivatorBadAction() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of(module));

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto("bad-action"))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito.verifyNoMoreInteractions(moduleActivator);
        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void moduleActivatorNoModuleFound() throws Exception
    {
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of());

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto("activate"))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito.verifyNoMoreInteractions(moduleActivator);
        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        assertEquals("\"Unable to apply module activation / deactivation!\"", result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getModuleIsActivated() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModule("testModule"))
            .thenReturn(module);

        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/isActivated/testModule")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleActivator.isActivated(module))
            .thenReturn(true);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("\"activated\"", result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getModuleIsNotActivated() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModule("testModule"))
            .thenReturn(module);

        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/isActivated/testModule")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleActivator.isActivated(module))
            .thenReturn(false);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("\"deactivated\"", result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void changeFlowStartupMode() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/startupMode")
            .content(createChangeFlowStartupModeDto("automatic", "comment" ))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito
            .verify(moduleService).setStartupType(Mockito.eq("testModule"),Mockito.eq("testFlow"),Mockito.eq(
            StartupType.AUTOMATIC),Mockito.eq("comment"),Mockito.eq("user"));
        Mockito
            .verify(moduleService).getModule(Mockito.eq("testModule"));
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(200, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void changeFlowStartupMode_withInvalidStartupType() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/startupMode")
            .content(createChangeFlowStartupModeDto("invalid", "comment" ))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(400, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void changeFlowStartupMode_toDisabled_withoutComment() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/startupMode")
            .content(createChangeFlowStartupModeDto("disabled", "" ))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();
        Mockito.verifyNoMoreInteractions(moduleService);
        assertEquals(400, result.getResponse().getStatus());

    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStartupMode_nullStartupControl() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/startupMode/testModule/testFlow")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleService.getStartupControl(Mockito.eq("testModule"),Mockito.eq("testFlow")))
            .thenReturn(null);



        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\",\"startupType\":\"MANUAL\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStartupMode_manualStartupControl() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/startupMode/testModule/testFlow")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleService.getStartupControl(Mockito.eq("testModule"),Mockito.eq("testFlow")))
            .thenReturn(getStartupControl(StartupType.MANUAL, null));


        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\",\"startupType\":\"MANUAL\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStartupMode_automaticStartupControl() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/startupMode/testModule/testFlow")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleService.getStartupControl("testModule","testFlow"))
            .thenReturn(getStartupControl(StartupType.AUTOMATIC, null));

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\",\"startupType\":\"AUTOMATIC\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void getFlowStartupMode_disabledStartupControl() throws Exception
    {
        RequestBuilder requestBuilder = MockMvcRequestBuilders.get("/rest/moduleControl/startupMode/testModule/testFlow")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        Mockito
            .when(moduleService.getStartupControl(Mockito.eq("testModule"),Mockito.eq("testFlow")))
            .thenReturn(getStartupControl(StartupType.DISABLED, "disabled"));


        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        JSONAssert.assertEquals("JSON Result must equal!",
            "{\"moduleName\":\"testModule\",\"flowName\":\"testFlow\",\"startupType\":\"DISABLED\",\"comment\":\"disabled\"}",
            result.getResponse().getContentAsString(),
            JSONCompareMode.LENIENT);
    }

    private String createModuleActivationDto(String action)
    {
        ModuleActivationDto moduleActivationDto = new ModuleActivationDto();
        moduleActivationDto.setAction(action);
        return mapper.writeValueAsString(moduleActivationDto);
    }

    private String createChangeStateDto(String action)
    {
        ChangeFlowStateDto changeFlowStateDto = new ChangeFlowStateDto("testModule","testFlow",action, "user");
        return mapper.writeValueAsString(changeFlowStateDto);
    }

    private String createChangeFlowStartupModeDto(String action,String comment)
    {
        ChangeFlowStartupModeDto dto = new ChangeFlowStartupModeDto("testModule","testFlow",action, comment, "user");
        return mapper.writeValueAsString(dto);
    }

    private StartupControl getStartupControl(StartupType startupType, String comment){
        return  new StartupControl() {
            @Override
            public String getModuleName() {
                return null;
            }

            @Override
            public String getFlowName() {
                return null;
            }

            @Override
            public StartupType getStartupType() {
                return startupType;
            }

            @Override
            public void setStartupType(StartupType startupType) {

            }

            @Override
            public boolean isAutomatic() {
                return false;
            }

            @Override
            public boolean isManual() {
                return false;
            }

            @Override
            public boolean isDisabled() {
                return false;
            }

            @Override
            public String getComment() {
                return comment;
            }

            @Override
            public void setComment(String comment) {

            }
        };
    }

    // XSS Security Tests

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_changeFlowStartupMode_invalidStartupTypeWithScript() throws Exception
    {
        String xssPayload = "<script>alert('XSS')</script>";
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/startupMode")
            .content(createChangeFlowStartupModeDto(xssPayload, "comment"))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify that the script tags are escaped
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;script&gt;") && responseContent.contains("&lt;/script&gt;"));
        // Verify that the raw script tags are NOT present
        org.junit.Assert.assertFalse("Response should not contain unescaped script tags",
            responseContent.contains("<script>"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_changeAllFlowStartupMode_invalidStartupTypeWithScript() throws Exception
    {
        String xssPayload = "<script>alert('XSS')</script>";
        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/startupMode/allFlows")
            .content(createChangeFlowStartupModeDto(xssPayload, "comment"))
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(400, result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify that the script tags are escaped
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;script&gt;") && responseContent.contains("&lt;/script&gt;"));
        // Verify that the raw script tags are NOT present
        org.junit.Assert.assertFalse("Response should not contain unescaped script tags",
            responseContent.contains("<script>"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_getFlow_withMaliciousModuleName() throws Exception
    {
        String xssModuleName = "<img src=x onerror=alert('XSS')>";
        String flowName = "testFlow";

        SimpleModule module = new SimpleModule(xssModuleName, null, Arrays.asList());
        Mockito
            .when(moduleService.getModule(xssModuleName))
            .thenReturn(module);

        RequestBuilder requestBuilder = MockMvcRequestBuilders
            .get("/rest/moduleControl/" + xssModuleName + "/" + flowName)
            .accept(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify that the malicious content is escaped
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;img") && responseContent.contains("onerror"));
        // Verify that the raw img tag is NOT present
        org.junit.Assert.assertFalse("Response should not contain unescaped img tag",
            responseContent.contains("<img src="));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_getFlow_withMaliciousFlowName() throws Exception
    {
        String moduleName = "testModule";
        String xssFlowName = "<iframe src='javascript:alert(1)'>";

        SimpleModule module = new SimpleModule(moduleName, null, Arrays.asList());
        Mockito
            .when(moduleService.getModule(moduleName))
            .thenReturn(module);

        RequestBuilder requestBuilder = MockMvcRequestBuilders
            .get("/rest/moduleControl/" + moduleName + "/" + xssFlowName)
            .accept(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify that the malicious content is escaped
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;iframe") && responseContent.contains("&gt;"));
        // Verify that the raw iframe tag is NOT present
        org.junit.Assert.assertFalse("Response should not contain unescaped iframe tag",
            responseContent.contains("<iframe"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_moduleActivator_withMaliciousAction() throws Exception
    {
        String xssAction = "<body onload=alert('XSS')>";
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of(module));

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto(xssAction))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify that the malicious content is escaped
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;body") && responseContent.contains("onload"));
        // Verify that the raw body tag is NOT present
        org.junit.Assert.assertFalse("Response should not contain unescaped body tag",
            responseContent.contains("<body"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void testXSS_moduleActivatorSuccessResponse_withMaliciousAction() throws Exception
    {
        String xssAction = "activate<script>alert(1)</script>";
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito
            .when(moduleService.getModules())
            .thenReturn(List.of(module));

        RequestBuilder requestBuilder = MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .accept(MediaType.APPLICATION_JSON_VALUE)
            .content(createModuleActivationDto(xssAction))
            .contentType(MediaType.APPLICATION_JSON_VALUE);

        MvcResult result = mockMvc.perform(requestBuilder).andReturn();

        // This should return FORBIDDEN since the action is invalid
        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        String responseContent = result.getResponse().getContentAsString();
        // Verify the response contains escaped content
        org.junit.Assert.assertTrue("Response should contain escaped HTML",
            responseContent.contains("&lt;script&gt;"));
    }

    // ---- authorisation levels: read, write, admin ----

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_can_get_module_flow_states() throws Exception
    {
        Flow flow = new TestFlow("test Flow", "testModule", "stopped");
        Mockito.when(moduleService.getModule("testModule")).thenReturn(new SimpleModule("testModule", null, Arrays.asList(flow)));
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/rest/moduleControl/testModule")
            .accept(MediaType.APPLICATION_JSON_VALUE)).andReturn();
        assertEquals(200, result.getResponse().getStatus());
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_cannot_change_flow_state() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.put("/rest/moduleControl")
            .content(createChangeStateDto("start"))
            .contentType(MediaType.APPLICATION_JSON_VALUE));
        Mockito.verifyNoInteractions(moduleService);
    }

    @Test
    @WithMockUser(authorities = "ReadBlueConsole")
    public void read_console_user_cannot_change_startup_mode() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.put("/rest/moduleControl/startupMode")
            .content(createChangeFlowStartupModeDto("manual", "comment"))
            .contentType(MediaType.APPLICATION_JSON_VALUE));
        Mockito.verifyNoInteractions(moduleService);
    }

    @Test
    @WithMockUser(authorities = "WriteBlueConsole")
    public void write_console_user_can_change_flow_state() throws Exception
    {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.put("/rest/moduleControl")
            .content(createChangeStateDto("start"))
            .contentType(MediaType.APPLICATION_JSON_VALUE)).andReturn();
        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(moduleService).startFlow("testModule", "testFlow", "user");
    }

    @Test
    @WithMockUser(authorities = "WriteBlueConsole")
    public void write_console_user_cannot_activate_module() throws Exception
    {
        AuthorisationAssertions.assertAccessDenied(mockMvc, MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .content(createModuleActivationDto("activate"))
            .contentType(MediaType.APPLICATION_JSON_VALUE));
        Mockito.verifyNoInteractions(moduleActivator);
    }

    @Test
    @WithMockUser(authorities = "ALL")
    public void all_user_can_activate_module() throws Exception
    {
        ConfiguredModuleImpl module = new ConfiguredModuleImpl("testModule", flowFactory);
        Mockito.when(moduleService.getModules()).thenReturn(List.of(module));
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.put("/rest/moduleControl/activator")
            .content(createModuleActivationDto("activate"))
            .contentType(MediaType.APPLICATION_JSON_VALUE)).andReturn();
        assertEquals(200, result.getResponse().getStatus());
        Mockito.verify(moduleActivator).activate(module);
    }
}
