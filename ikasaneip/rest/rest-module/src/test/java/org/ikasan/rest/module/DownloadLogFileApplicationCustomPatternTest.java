package org.ikasan.rest.module;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Downloads with the allowed log file name pattern set by the ikasan.logs.download.allowed.filename.pattern property.
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { DownloadLogFileApplication.class, MockedUserServiceTestConfig.class },
    // properties format, as in application.properties: each backslash of the regex is doubled
    properties = DownloadLogFileApplication.ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + "=my-module\\\\.log(\\\\.\\\\d+)?")
public class DownloadLogFileApplicationCustomPatternTest {

    // downloads must come from under user.dir, so the log files are written below target
    @Rule
    public TemporaryFolder logs = new TemporaryFolder(new File(System.getProperty("user.dir"), "target"));

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @Before
    public void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadsFileMatchingConfiguredPattern() throws Exception {
        File log = logs.newFile("my-module.log.3");
        Files.write(log.toPath(), "custom logging".getBytes(StandardCharsets.UTF_8));

        MvcResult results = download(log)
            .andExpect(request().asyncStarted())
            .andDo(MvcResult::getAsyncResult)
            .andExpect(status().is(HttpStatus.OK.value()))
            .andReturn();

        Assert.assertEquals("custom logging", results.getResponse().getContentAsString());
        Assert.assertEquals("attachment;filename=my-module.log.3", results.getResponse().getHeader("Content-Disposition"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void refusesDefaultNameNotMatchingConfiguredPattern() throws Exception {
        File log = logs.newFile("application.log");
        Files.write(log.toPath(), "application logging".getBytes(StandardCharsets.UTF_8));

        MvcResult results = download(log)
            .andExpect(request().asyncStarted())
            .andDo(MvcResult::getAsyncResult)
            .andExpect(status().is(HttpStatus.INTERNAL_SERVER_ERROR.value()))
            .andReturn();

        Assert.assertEquals("Not able to download the file for [" + log.getAbsolutePath() + "]. "
                + "Log file name must match the pattern [my-module\\.log(\\.\\d+)?]",
            results.getResponse().getContentAsString());
    }

    private ResultActions download(File log) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders
            .get("/rest/logs/downloadLogFile?maxFileSize=20971520&fullFilePath=" + log.getAbsolutePath())
            .accept(MediaType.APPLICATION_OCTET_STREAM_VALUE)
            .contentType(MediaType.APPLICATION_OCTET_STREAM_VALUE));
    }
}
