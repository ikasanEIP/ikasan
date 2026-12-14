package org.ikasan.rest.module;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit4.SpringJUnit4ClassRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The allowed log file name pattern and the size cap, set through Spring properties.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { DownloadLogFileApplication.class, MockedUserServiceTestConfig.class },
    properties = {
        // properties format, as in application.properties: each backslash of the regex is doubled
        DownloadLogFileApplication.ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + "=my-module\\\\.log(\\\\.\\\\d+)?",
        DownloadLogFileApplication.MAX_FILE_SIZE_PROPERTY + "=20"
    })
public class DownloadLogFileApplicationCustomPatternTest {

    @Rule
    public TemporaryFolder workingDirectory = new TemporaryFolder();

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    private final String userDir = System.getProperty("user.dir");

    private Path logs;

    @Before
    public void setUp() throws IOException {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
        logs = Files.createDirectory(workingDirectory.getRoot().toPath().resolve("logs"));
        Files.write(logs.resolve("my-module.log.3"), "custom logging".getBytes(StandardCharsets.UTF_8));
        Files.write(logs.resolve("my-module.log"), "more than twenty bytes of logging".getBytes(StandardCharsets.UTF_8));
        Files.write(logs.resolve("application.log"), "application logging".getBytes(StandardCharsets.UTF_8));
        System.setProperty("user.dir", workingDirectory.getRoot().toString());
    }

    @After
    public void tearDown() {
        System.setProperty("user.dir", userDir);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadsFileMatchingConfiguredPattern() throws Exception {
        MvcResult results = download(logs.resolve("my-module.log.3"), HttpStatus.OK);

        Assert.assertEquals("custom logging", results.getResponse().getContentAsString());
        Assert.assertEquals("attachment; filename=\"my-module.log.3\"", results.getResponse().getHeader("Content-Disposition"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void refusesDefaultNameNotMatchingConfiguredPattern() throws Exception {
        // the configured pattern replaces the default rather than adding to it
        MvcResult results = download(logs.resolve("application.log"), HttpStatus.FORBIDDEN);

        Assert.assertEquals("The log file is not permitted to be downloaded.", results.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void refusesFileOverConfiguredSizeCap() throws Exception {
        download(logs.resolve("my-module.log"), HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void listsOnlyFilesMatchingConfiguredPatternAndCap() throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/listLogFiles")
                .param("maxFileSize", "20971520")
                .accept(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(status().is(HttpStatus.OK.value()))
            .andReturn().getResponse().getContentAsString();

        Assert.assertTrue(response.contains("my-module.log.3"));
        Assert.assertFalse("over the size cap", response.contains("\\\"my-module.log\\\""));
        Assert.assertFalse("not matching the pattern", response.contains("application.log"));
    }

    private MvcResult download(Path log, HttpStatus expectedStatus) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/downloadLogFile")
                .param("fullFilePath", log.toString())
                .param("maxFileSize", "20971520")
                .accept(MediaType.APPLICATION_OCTET_STREAM_VALUE))
            .andExpect(request().asyncStarted())
            .andDo(MvcResult::getAsyncResult)
            .andExpect(status().is(expectedStatus.value()))
            .andReturn();
    }
}
