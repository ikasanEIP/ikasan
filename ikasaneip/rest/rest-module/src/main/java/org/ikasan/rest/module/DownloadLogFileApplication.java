package org.ikasan.rest.module;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.ikasan.rest.module.security.IkasanAdmin;
import org.springframework.util.FileCopyUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@RequestMapping("/rest/logs")
@RestController
public class DownloadLogFileApplication {

    private static final Logger LOG = LoggerFactory.getLogger(DownloadLogFileApplication.class);

    /** Property holding the regular expression that the name of a downloaded log file must match. */
    public static final String ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY = "ikasan.logs.download.allowed.filename.pattern";

    /**
     * Default for {@value #ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY}: application.log, h2.log or h2-server.log,
     * optionally followed by a numeric rollover suffix (for example .1, .2026-12-02 or .2026-12-02.13) and optionally
     * compressed (.gz or .zip), for example application.log.2026-12-02.13.gz.
     */
    public static final String DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN =
        "(application|h2|h2-server)\\.log(\\.\\d+([.\\-_]\\d+)*)?(\\.(gz|zip))?";

    private static final String DEFAULT_ALLOWED_LOG_FILE_NAMES_MESSAGE = "Log file name must be one of the following" +
        "[application.log, h2.log, h2-server.log], optionally followed by a numeric rollover suffix " +
        "and .gz or .zip, for example application.log.2026-12-02.13.gz";

    private Pattern allowedLogFileName = Pattern.compile(DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN);

    private String allowedLogFileNamesMessage = DEFAULT_ALLOWED_LOG_FILE_NAMES_MESSAGE;

    private final JsonMapper mapper;

    /**
     * Constructor for the DownloadLogFileApplication class.
     * Initializes the JSON mapper to parse and deserialize JSON data.
     * The configured JSON mapper is set to ignore unknown properties during deserialization.
     */
    public DownloadLogFileApplication() {
        this.mapper = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .build();
    }

    /**
     * Sets the regular expression that the name (not the path) of a downloaded log file must match in full.
     * A blank value keeps {@link #DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN}.
     *
     * @param allowedLogFileNamePattern the regular expression, from {@value #ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY}
     * @throws IllegalArgumentException if the value is not a valid regular expression
     */
    @Value("${" + ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + ":}")
    public void setAllowedLogFileNamePattern(String allowedLogFileNamePattern) {
        if (StringUtils.isBlank(allowedLogFileNamePattern)) {
            this.allowedLogFileName = Pattern.compile(DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN);
            this.allowedLogFileNamesMessage = DEFAULT_ALLOWED_LOG_FILE_NAMES_MESSAGE;
            return;
        }
        try {
            this.allowedLogFileName = Pattern.compile(allowedLogFileNamePattern);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("Property " + ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + " is not a valid "
                + "regular expression [" + allowedLogFileNamePattern + "]", e);
        }
        this.allowedLogFileNamesMessage = "Log file name must match the pattern [" + allowedLogFileNamePattern + "]";
    }

    /**
     * Retrieves a list of log files filtered by maximum file size.
     *
     * @param maxFileSizeInBytes The maximum size in bytes for the log files to be included
     * @return ResponseEntity representing the list of log files in JSON format
     */
    @RequestMapping(method = RequestMethod.GET, path = {"/listLogFiles"}, produces = {MediaType.APPLICATION_JSON_VALUE})
    @IkasanAdmin
    public ResponseEntity listLogFiles(@RequestParam(required = true, name = "maxFileSize") long maxFileSizeInBytes) {

        try {
            Path path = Path.of(System.getProperty("user.dir"), "logs");

            // If directory does not exist then return nothing
            File[] filesList = new File(path.toUri()).listFiles();
            if (filesList == null) {
                return new ResponseEntity(HttpStatus.NO_CONTENT);
            }

            // Get all files in the directory and put them in a Map
            Map<String, String> files = new HashMap<>();
            for (File file : filesList) {
                if (file.getAbsoluteFile().isFile()) {
                    if (StringUtils.containsAny(file.getName(), "application.log", "h2.log", "h2-server.log")
                                && file.length() < maxFileSizeInBytes) {
                        files.put(file.getName(), file.getAbsoluteFile().toString());
                    }
                }
            }

            // If no files in directory then return nothing
            if (files.isEmpty()) {
                return new ResponseEntity(HttpStatus.NO_CONTENT);
            }

            try {
                String jsonResponse = this.mapper.writeValueAsString(files);
                return new ResponseEntity(jsonResponse, HttpStatus.OK);

            } catch (JacksonException e) {
                LOG.error("Unable to convert the list of files to JSON", e);
                return new ResponseEntity("Unable to convert the list of files to JSON", HttpStatus.BAD_REQUEST);
            }
        } catch (Exception e) {
            LOG.error("Bad request made and unable to list the files in the log folder", e);
            return new ResponseEntity("Bad request made and unable to list the files in the log folder", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Downloads a log file based on the given full file path and maximum file size.
     *
     * @param fullFilePath The full file path of the log file to download
     * @param maxFileSizeInBytes The maximum size in bytes of the log file to be downloaded
     * @return ResponseEntity containing the downloaded log file as octet-stream
     */
    @RequestMapping(method = RequestMethod.GET, path = {"/downloadLogFile"}, produces = {MediaType.APPLICATION_OCTET_STREAM_VALUE})
    @IkasanAdmin
    public ResponseEntity<StreamingResponseBody> downloadLogFile(@RequestParam(required = true, name = "fullFilePath") String fullFilePath,
                                                                 @RequestParam(required = true, name = "maxFileSize") long maxFileSizeInBytes) {
        try {
            Path normalizedPath = Path.of(fullFilePath).normalize().toAbsolutePath();
            File file = normalizedPath.toFile();
            Path path = Path.of(System.getProperty("user.dir"));

            String filename = file.getName();
            boolean allowedLogFile = this.allowedLogFileName.matcher(filename).matches();

            if(!file.toPath().startsWith(path)) {
                return ResponseEntity
                    .internalServerError()
                    .header("Content-Disposition", "attachment;filename=" + filename)
                    .contentType(MediaType.valueOf(MediaType.APPLICATION_OCTET_STREAM_VALUE))
                    .body(outputStream -> {
                        String errorMessage = "An invalid file path has been provided. You are not permitted to " +
                            "download from this location!";
                        outputStream.write(errorMessage.getBytes());
                        outputStream.close();
                    });
            }

            if(allowedLogFile
                && file.exists()
                && file.isFile()
                && file.length() < maxFileSizeInBytes) {
                InputStream inputStream = new FileInputStream(file);
                StreamingResponseBody body = outputStream -> FileCopyUtils.copy(inputStream, outputStream);

                return ResponseEntity
                    .ok()
                    .header("Content-Disposition", "attachment;filename=" + filename)
                    .contentType(MediaType.valueOf(MediaType.APPLICATION_OCTET_STREAM_VALUE))
                    .body(body);
            } else {
                String errorMsg = "Not able to download the file for [" + file.getAbsolutePath() + "]. ";
                if(!allowedLogFile) {
                    errorMsg = errorMsg + this.allowedLogFileNamesMessage;
                }
                else if(!file.exists()) {
                    errorMsg = errorMsg +
                        "The file does not exist!";
                }
                else if(!file.isFile()) {
                    errorMsg = errorMsg +
                        "The file is in fact not a file!";
                }
                else {
                    errorMsg = errorMsg +
                        "Log file is too big to download. Maximum size allowed is " + maxFileSizeInBytes + " bytes.";
                }

                String finalErrorMsg = errorMsg;
                LOG.error("Something has gone wrong when trying to download the file [{}], error[{}]!"
                    , fullFilePath, errorMsg);
                return ResponseEntity
                    .internalServerError()
                    .header("Content-Disposition", "attachment;filename=" + filename)
                    .contentType(MediaType.valueOf(MediaType.APPLICATION_OCTET_STREAM_VALUE))
                    .body(outputStream -> {
                        outputStream.write(finalErrorMsg.getBytes());
                        outputStream.close();
                    });
            }
        } catch (Exception e) {
            LOG.error("Something has gone wrong when trying to download the file [{}]", fullFilePath, e);
            return ResponseEntity
                .internalServerError()
                .header("Content-Disposition", "attachment;filename=error.txt")
                .contentType(MediaType.valueOf(MediaType.APPLICATION_OCTET_STREAM_VALUE))
                .body(outputStream -> {
                    String errorMsg = "Something has gone wrong when trying to download the file [" + fullFilePath + "]";
                    outputStream.write(errorMsg.getBytes());
                    outputStream.close();
                });
        }
    }

}
