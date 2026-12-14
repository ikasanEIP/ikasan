package org.ikasan.rest.module;

import org.hamcrest.core.IsInstanceOf;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.internal.matchers.ThrowableCauseMatcher;
import org.junit.rules.ExpectedException;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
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
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Each test runs with user.dir set to a temporary directory holding:
 * <pre>
 * logs/application.log          "Some application logging" (24 bytes)
 * logs/h2.log                   "Some h2 db logging" (18 bytes)
 * logs/some-random-file.txt
 * config/application.properties outside the logs directory
 * config/application.log        outside the logs directory, with an allowed name
 * </pre>
 */
@RunWith(SpringJUnit4ClassRunner.class)
@SpringBootTest(classes = { DownloadLogFileApplication.class, MockedUserServiceTestConfig.class })
public class DownloadLogFileApplicationTest {

    private static final String APPLICATION_LOG_CONTENT = "Some application logging";
    private static final String H2_LOG_CONTENT = "Some h2 db logging";
    private static final String NOT_PERMITTED = "The log file is not permitted to be downloaded.";
    private static final String DOES_NOT_EXIST = "The log file does not exist.";

    @Rule
    public ExpectedException exceptionRule = ExpectedException.none();

    @Rule
    public TemporaryFolder workingDirectory = new TemporaryFolder();

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DownloadLogFileApplication downloadLogFileApplication;

    private MockMvc mockMvc;

    private final String userDir = System.getProperty("user.dir");

    private Path logs;

    private Path config;

    @Before
    public void setUp() throws IOException {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        Path root = workingDirectory.getRoot().toPath();
        logs = Files.createDirectory(root.resolve("logs"));
        config = Files.createDirectory(root.resolve("config"));
        write(logs.resolve("application.log"), APPLICATION_LOG_CONTENT);
        write(logs.resolve("h2.log"), H2_LOG_CONTENT);
        write(logs.resolve("some-random-file.txt"), "Not a log file");
        write(config.resolve("application.properties"), "secret=value");
        write(config.resolve("application.log"), "Not in the logs directory");

        System.setProperty("user.dir", root.toString());
    }

    @After
    public void tearDown() {
        System.setProperty("user.dir", userDir);
        downloadLogFileApplication.setAllowedLogFileNamePattern("");
        downloadLogFileApplication.setMaxFileSize(DownloadLogFileApplication.DEFAULT_MAX_FILE_SIZE);
    }

    // ==================== listLogFiles ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void listLogFilesTest() throws Exception {
        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertTrue(response.contains("application.log"));
        Assert.assertTrue(response.contains("h2.log"));
        Assert.assertTrue("Should map the name to its path in the logs directory",
            response.contains(jsonEscaped(logs.resolve("application.log").toString())));
    }

    @Test
    @WithMockUser(authorities = "readonly")
    public void listLogFilesTestWithReadOnlyUser() throws Exception {
        exceptionRule.expect(new ThrowableCauseMatcher(new IsInstanceOf(AccessDeniedException.class)));

        mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/listLogFiles").param("maxFileSize", "20971520")
            .accept(MediaType.APPLICATION_JSON_VALUE));
    }

    @Test
    @WithMockUser(authorities = "ALL")
    public void test_listLogFiles_with_ALL_authority() throws Exception {
        Assert.assertTrue(listLogFiles(20971520, HttpStatus.OK).contains("application.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void listLogFilesTooBigTest() throws Exception {
        // application.log is 24 bytes, so it is not returned
        String response = listLogFiles(20, HttpStatus.OK);

        Assert.assertTrue(response.contains("h2.log"));
        Assert.assertFalse(response.contains("application.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_with_empty_directory() throws Exception {
        // a working directory with no logs subdirectory
        System.setProperty("user.dir", workingDirectory.newFolder("no-logs-here").toString());

        listLogFiles(20971520, HttpStatus.NO_CONTENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_all_files_filtered_by_size() throws Exception {
        listLogFiles(1, HttpStatus.NO_CONTENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_excludes_non_log_files() throws Exception {
        Assert.assertFalse(listLogFiles(20971520, HttpStatus.OK).contains("some-random-file.txt"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_exact_size_boundary() throws Exception {
        // h2.log is 18 bytes and application.log 24 bytes; a file must be smaller than the limit (< not <=)
        listLogFiles(18, HttpStatus.NO_CONTENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_size_just_above_boundary() throws Exception {
        String response = listLogFiles(19, HttpStatus.OK);

        Assert.assertTrue(response.contains("h2.log"));
        Assert.assertFalse(response.contains("application.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_json_format_valid() throws Exception {
        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertTrue("Should be valid JSON with braces", response.startsWith("\"{"));
        Assert.assertTrue("Should be valid JSON with braces", response.endsWith("}\""));
        Assert.assertTrue("Should contain key-value pairs", response.contains(":"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_zero_max_size() throws Exception {
        listLogFiles(0, HttpStatus.NO_CONTENT);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_very_large_max_size() throws Exception {
        String response = listLogFiles(999999999, HttpStatus.OK);

        Assert.assertTrue(response.contains("application.log"));
        Assert.assertTrue(response.contains("h2.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_excludes_names_that_cannot_be_downloaded() throws Exception {
        // these contain an allowed name, which was once enough to be listed, but cannot be downloaded
        write(logs.resolve("application.log.bak"), "backup");
        write(logs.resolve("application.log.2026-12-02.0.gz"), "rolled");

        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertFalse(response.contains("application.log.bak"));
        Assert.assertFalse("Rolled files are only listed once opted in", response.contains("application.log.2026-12-02.0.gz"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_honours_configured_pattern() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern("my-module\\.log(\\.\\d+)?");
        write(logs.resolve("my-module.log.3"), "custom logging");

        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertTrue(response.contains("my-module.log.3"));
        Assert.assertFalse("The configured pattern replaces the default", response.contains("application.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_lists_rolled_files_when_opted_in() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern(DownloadLogFileApplication.ROLLED_LOG_FILE_NAME_PATTERN);
        write(logs.resolve("application.log.2026-12-02.0.gz"), "rolled");

        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertTrue(response.contains("application.log.2026-12-02.0.gz"));
        Assert.assertTrue(response.contains("\\\"application.log\\\""));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_honours_server_size_cap() throws Exception {
        downloadLogFileApplication.setMaxFileSize(20);

        String response = listLogFiles(20971520, HttpStatus.OK);

        Assert.assertTrue(response.contains("h2.log"));
        Assert.assertFalse("The request cannot raise the server cap", response.contains("application.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_excludes_symlink_out_of_logs() throws Exception {
        symlink(logs.resolve("h2-server.log"), config.resolve("application.properties"));

        Assert.assertFalse(listLogFiles(20971520, HttpStatus.OK).contains("h2-server.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_listLogFiles_excludes_directories() throws Exception {
        Files.createDirectory(logs.resolve("h2-server.log"));

        Assert.assertFalse(listLogFiles(20971520, HttpStatus.OK).contains("h2-server.log"));
    }

    // ==================== downloadLogFile: allowed ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadLogFileTest() throws Exception {
        MvcResult result = downloadLogFile(logs.resolve("application.log").toString(), 20971520, HttpStatus.OK);

        Assert.assertEquals(APPLICATION_LOG_CONTENT, result.getResponse().getContentAsString());
        Assert.assertEquals(MediaType.APPLICATION_OCTET_STREAM_VALUE, result.getResponse().getContentType());
        Assert.assertEquals("attachment; filename=\"application.log\"", result.getResponse().getHeader("Content-Disposition"));
        Assert.assertEquals(APPLICATION_LOG_CONTENT.length(), result.getResponse().getContentLength());
    }

    @Test
    @WithMockUser(authorities = "ALL")
    public void test_downloadLogFile_with_ALL_authority() throws Exception {
        MvcResult result = downloadLogFile(logs.resolve("application.log").toString(), 20971520, HttpStatus.OK);

        Assert.assertEquals(APPLICATION_LOG_CONTENT, result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "readonly")
    public void downloadLogFileTestReadOnly() throws Exception {
        exceptionRule.expect(new ThrowableCauseMatcher(new IsInstanceOf(AccessDeniedException.class)));

        mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/downloadLogFile")
            .param("fullFilePath", logs.resolve("application.log").toString())
            .param("maxFileSize", "20971520")
            .accept(MediaType.APPLICATION_OCTET_STREAM_VALUE));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_h2_log() throws Exception {
        MvcResult result = downloadLogFile(logs.resolve("h2.log").toString(), 20971520, HttpStatus.OK);

        Assert.assertEquals(H2_LOG_CONTENT, result.getResponse().getContentAsString());
        Assert.assertEquals("attachment; filename=\"h2.log\"", result.getResponse().getHeader("Content-Disposition"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_with_normalized_path() throws Exception {
        // ./ and sub/../ are normalised away, leaving a path inside the logs directory
        String path = logs + "/./sub/../application.log";

        MvcResult result = downloadLogFile(path, 20971520, HttpStatus.OK);

        Assert.assertEquals(APPLICATION_LOG_CONTENT, result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_real_path_of_logs_directory() throws Exception {
        // a caller may send the path with symbolic links already resolved (for example /private/var on macOS)
        String path = logs.toRealPath().resolve("application.log").toString();

        MvcResult result = downloadLogFile(path, 20971520, HttpStatus.OK);

        Assert.assertEquals(APPLICATION_LOG_CONTENT, result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_size_just_above_boundary() throws Exception {
        long size = Files.size(logs.resolve("h2.log"));

        MvcResult result = downloadLogFile(logs.resolve("h2.log").toString(), size + 1, HttpStatus.OK);

        Assert.assertEquals(H2_LOG_CONTENT, result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_rolled_file_when_opted_in() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern(DownloadLogFileApplication.ROLLED_LOG_FILE_NAME_PATTERN);
        byte[] content = new byte[] {0x1f, (byte) 0x8b, 0x08, 0x00, 0x01, 0x02};
        Path rolled = logs.resolve("application.log.2026-12-02.0.gz");
        Files.write(rolled, content);

        MvcResult result = downloadLogFile(rolled.toString(), 20971520, HttpStatus.OK);

        Assert.assertArrayEquals(content, result.getResponse().getContentAsByteArray());
        Assert.assertEquals("attachment; filename=\"application.log.2026-12-02.0.gz\"",
            result.getResponse().getHeader("Content-Disposition"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_content_disposition_is_escaped() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern(".*\\.log");
        Path quoted = logs.resolve("quote\";x=y.log");
        Path accented = logs.resolve("journal-été.log");
        write(quoted, "quoted");
        write(accented, "accented");

        Assert.assertEquals("attachment; filename=\"quote\\\";x=y.log\"",
            downloadLogFile(quoted.toString(), 20971520, HttpStatus.OK).getResponse().getHeader("Content-Disposition"));
        Assert.assertTrue(downloadLogFile(accented.toString(), 20971520, HttpStatus.OK).getResponse()
            .getHeader("Content-Disposition").contains("filename*=UTF-8''journal-%C3%A9t%C3%A9.log"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_in_subdirectory_of_logs() throws Exception {
        Path archive = Files.createDirectory(logs.resolve("archive"));
        write(archive.resolve("application.log"), "archived logging");

        MvcResult result = downloadLogFile(archive.resolve("application.log").toString(), 20971520, HttpStatus.OK);

        Assert.assertEquals("archived logging", result.getResponse().getContentAsString());
    }

    // ==================== downloadLogFile: name not allowed (403) ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadLogFileNotAllowedTest() throws Exception {
        String path = logs.resolve("some-random-file.txt").toString();

        MvcResult result = downloadLogFile(path, 20971520, HttpStatus.FORBIDDEN);

        assertGenericError(result, NOT_PERMITTED, path);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_rolled_file_refused_by_default() throws Exception {
        Path rolled = logs.resolve("application.log.2026-12-02.0.gz");
        write(rolled, "rolled");

        downloadLogFile(rolled.toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_directory_with_allowed_name_refused() throws Exception {
        Path directory = Files.createDirectory(logs.resolve("h2-server.log"));

        downloadLogFile(directory.toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_blank_pattern_falls_back_to_default() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern("my-module\\.log");
        downloadLogFileApplication.setAllowedLogFileNamePattern("   ");
        write(logs.resolve("my-module.log"), "custom logging");

        downloadLogFile(logs.resolve("application.log").toString(), 20971520, HttpStatus.OK);
        downloadLogFile(logs.resolve("my-module.log").toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    // ==================== downloadLogFile: outside the logs directory (403) ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_allowed_name_outside_logs_refused() throws Exception {
        // under user.dir but not under user.dir/logs
        String path = config.resolve("application.log").toString();

        MvcResult result = downloadLogFile(path, 20971520, HttpStatus.FORBIDDEN);

        assertGenericError(result, NOT_PERMITTED, path);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_dot_dot_with_allowed_name_refused() throws Exception {
        downloadLogFileApplication.setAllowedLogFileNamePattern(DownloadLogFileApplication.ROLLED_LOG_FILE_NAME_PATTERN);
        write(config.resolve("application.log.1"), "Not in the logs directory");

        downloadLogFile(logs + "/../config/application.log.1", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_loose_pattern_still_limited_to_logs() throws Exception {
        // the pattern only narrows what may be downloaded from logs; it never widens where files can come from
        downloadLogFileApplication.setAllowedLogFileNamePattern(".*");

        downloadLogFile(config.resolve("application.properties").toString(), 20971520, HttpStatus.FORBIDDEN);
        downloadLogFile(logs + "/../config/application.properties", 20971520, HttpStatus.FORBIDDEN);
        downloadLogFile(logs.resolve("some-random-file.txt").toString(), 20971520, HttpStatus.OK);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_symlink_out_of_logs_refused() throws Exception {
        Path link = symlink(logs.resolve("h2-server.log"), config.resolve("application.properties"));

        MvcResult result = downloadLogFile(link.toString(), 20971520, HttpStatus.FORBIDDEN);

        Assert.assertFalse(result.getResponse().getContentAsString().contains("secret"));
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_symlink_to_disallowed_name_in_logs_refused() throws Exception {
        // the name that matters is that of the file the link resolves to
        Path link = symlink(logs.resolve("h2-server.log"), logs.resolve("some-random-file.txt"));

        downloadLogFile(link.toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_path_traversal_with_dot_dot_blocked() throws Exception {
        downloadLogFile(logs + "/../../../../../../etc/passwd", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_path_normalization_prevents_escape() throws Exception {
        downloadLogFile(logs + "/./sub/../../config/application.log", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_absolute_path_outside_working_dir_blocked() throws Exception {
        downloadLogFile("/etc/passwd", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_temp_directory_access_blocked() throws Exception {
        downloadLogFile(Path.of(System.getProperty("java.io.tmpdir"), "application.log").toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_home_directory_access_blocked() throws Exception {
        downloadLogFile(Path.of(System.getProperty("user.home"), "application.log").toString(), 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_relative_path_blocked() throws Exception {
        // relative paths resolve against the JVM's working directory, not user.dir/logs
        downloadLogFile("application.log", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_path_traversal_encoded_blocked() throws Exception {
        downloadLogFile("..%2F..%2F..%2Fetc%2Fpasswd", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_double_encoded_path_traversal() throws Exception {
        downloadLogFile("%252E%252E%252F%252E%252E%252Fetc%252Fpasswd", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_windows_path_traversal_blocked() throws Exception {
        downloadLogFile("..\\..\\..\\windows\\system32\\config\\sam", 20971520, HttpStatus.FORBIDDEN);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_null_byte_injection() throws Exception {
        downloadLogFile(logs + "/application.log\u0000.txt", 20971520, HttpStatus.FORBIDDEN);
    }

    // ==================== downloadLogFile: missing (404) ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadLogFileDoesNotExistTest() throws Exception {
        String path = logs.resolve("h2-server.log").toString();

        MvcResult result = downloadLogFile(path, 20971520, HttpStatus.NOT_FOUND);

        assertGenericError(result, DOES_NOT_EXIST, path);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_logs_directory_missing() throws Exception {
        System.setProperty("user.dir", workingDirectory.newFolder("no-logs-here").toString());

        downloadLogFile(Path.of(System.getProperty("user.dir"), "logs", "application.log").toString(), 20971520, HttpStatus.NOT_FOUND);
    }

    // ==================== downloadLogFile: too large (413) ====================

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void downloadLogFileTooBigTest() throws Exception {
        String path = logs.resolve("application.log").toString();

        MvcResult result = downloadLogFile(path, 20, HttpStatus.PAYLOAD_TOO_LARGE);

        assertGenericError(result, "The log file is too big to download. Maximum size allowed is 20 bytes.", path);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_exact_size_boundary() throws Exception {
        // a file must be smaller than the limit (< not <=)
        long size = Files.size(logs.resolve("h2.log"));

        downloadLogFile(logs.resolve("h2.log").toString(), size, HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_zero_max_size() throws Exception {
        downloadLogFile(logs.resolve("application.log").toString(), 0, HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @Test
    @WithMockUser(authorities = "WebServiceAdmin")
    public void test_downloadLogFile_request_cannot_raise_server_cap() throws Exception {
        downloadLogFileApplication.setMaxFileSize(20);

        MvcResult result = downloadLogFile(logs.resolve("application.log").toString(), 20971520, HttpStatus.PAYLOAD_TOO_LARGE);

        Assert.assertEquals("The log file is too big to download. Maximum size allowed is 20 bytes.",
            result.getResponse().getContentAsString());
        downloadLogFile(logs.resolve("h2.log").toString(), 20971520, HttpStatus.OK);
    }

    @Test
    public void test_non_positive_server_cap_falls_back_to_default() {
        DownloadLogFileApplication application = new DownloadLogFileApplication();
        application.setMaxFileSize(0);
        application.setMaxFileSize(-1);
        // no exception; the default applies, which the endpoint tests above cover
    }

    // ==================== allowed log file name patterns ====================

    @Test
    public void defaultLogFileNamesTest() {
        Pattern pattern = Pattern.compile(DownloadLogFileApplication.DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN);
        assertMatches(pattern, true, "application.log", "h2.log", "h2-server.log");
        assertMatches(pattern, false, "application.log.1", "application.log.2026-12-02.0.gz", "some-random-file.txt",
            "APPLICATION.LOG", "application.logx", "xapplication.log", "application_log");
    }

    @Test
    public void rolledLogFileNamesTest() {
        Pattern pattern = Pattern.compile(DownloadLogFileApplication.ROLLED_LOG_FILE_NAME_PATTERN);
        String longName = "application.log." + "1".repeat(200) + ".gz";
        assertMatches(pattern, true, "application.log", "h2.log", "h2-server.log", "application.log.1",
            "application.log.2026-12-02", "application.log.2026-12-02.13", "application.log.2026-12-02.13.gz",
            // Logback %i starts at 0: the logback-spring.xml Ikasan modules ship with uses application.log.%d.%i.gz
            "application.log.2026-12-02.0.gz",
            "h2.log.2026-12-02.zip", "h2-server.log.3.gz", "application.log.gz", longName);
        assertMatches(pattern, false, "some-random-file.txt", "application.log.doesNotExist.log",
            "application.log.2026-12-02.13.gz.txt", "application.log.1.", "application.log.tar", "application.logx",
            "xapplication.log", "other.log.2026-12-02.gz", "application.log.2026-12-02.sh", "application.log..",
            "application.log.bak", "APPLICATION.LOG", longName + ".txt");
    }

    @Test
    public void invalidAllowedLogFileNamePatternTest() {
        DownloadLogFileApplication application = new DownloadLogFileApplication();
        IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class,
            () -> application.setAllowedLogFileNamePattern("application.log("));
        Assert.assertTrue(e.getMessage().contains(DownloadLogFileApplication.ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY));
    }

    // ==================== helpers ====================

    private String listLogFiles(long maxFileSize, HttpStatus expectedStatus) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/listLogFiles")
                .param("maxFileSize", String.valueOf(maxFileSize))
                .accept(MediaType.APPLICATION_JSON_VALUE)
                .contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(status().is(expectedStatus.value()))
            .andReturn()
            .getResponse()
            .getContentAsString();
    }

    private MvcResult downloadLogFile(String fullFilePath, long maxFileSize, HttpStatus expectedStatus) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get("/rest/logs/downloadLogFile")
                .param("fullFilePath", fullFilePath)
                .param("maxFileSize", String.valueOf(maxFileSize))
                .accept(MediaType.APPLICATION_OCTET_STREAM_VALUE))
            .andExpect(request().asyncStarted())
            .andDo(MvcResult::getAsyncResult)
            .andExpect(status().is(expectedStatus.value()))
            .andReturn();
    }

    /**
     * Error responses carry a short generic message only: no server path, pattern or attachment header.
     */
    private void assertGenericError(MvcResult result, String expectedMessage, String requestedPath) throws Exception {
        String body = result.getResponse().getContentAsString();
        Assert.assertEquals(expectedMessage, body);
        Assert.assertFalse(body.contains(requestedPath));
        Assert.assertFalse(body.contains(logs.toString()));
        Assert.assertTrue(result.getResponse().getContentType().startsWith(MediaType.TEXT_PLAIN_VALUE));
        Assert.assertNull(result.getResponse().getHeader("Content-Disposition"));
    }

    private static void assertMatches(Pattern pattern, boolean expected, String... names) {
        for (String name : names) {
            Assert.assertEquals(name + (expected ? " should" : " should not") + " match " + pattern,
                expected, pattern.matcher(name).matches());
        }
    }

    private static void write(Path file, String content) throws IOException {
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private static Path symlink(Path link, Path target) throws IOException {
        try {
            return Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | IOException e) {
            // for example on Windows without the privilege to create links
            Assume.assumeNoException("Symbolic links cannot be created here", e);
            return null;
        }
    }

    private static String jsonEscaped(String value) {
        // listLogFiles returns the JSON map as a JSON string, so the map's backslashes and quotes are escaped twice
        return value.replace("\\", "\\\\\\\\");
    }
}
