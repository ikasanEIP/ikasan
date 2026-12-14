package org.ikasan.rest.module;

import org.apache.commons.lang3.StringUtils;
import org.ikasan.rest.module.security.IkasanAdmin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lists and downloads the module's log files.
 *
 * Only regular files directly or indirectly under {user.dir}/logs, after symbolic links are resolved, whose name
 * matches the allowed log file name pattern are listed or downloaded. The pattern only narrows what may be downloaded
 * from that directory; it never widens where files can come from.
 */
@RequestMapping("/rest/logs")
@RestController
public class DownloadLogFileApplication {

    private static final Logger LOG = LoggerFactory.getLogger(DownloadLogFileApplication.class);

    /** Property holding the regular expression that the name of a listed or downloaded log file must match. */
    public static final String ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY = "ikasan.logs.download.allowed.filename.pattern";

    /** Property holding the largest log file, in bytes, that may be listed or downloaded. */
    public static final String MAX_FILE_SIZE_PROPERTY = "ikasan.logs.download.max.file.size";

    /** Default for {@value #ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY}: application.log, h2.log or h2-server.log only. */
    public static final String DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN = "(application|h2|h2-server)\\.log";

    /**
     * A value for {@value #ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY} that also allows rolled log files: the default
     * names, optionally followed by a numeric rollover suffix (for example .1, .2026-12-02 or .2026-12-02.0) and
     * optionally compressed (.gz or .zip). It matches the rolled files of the logback-spring.xml that Ikasan modules
     * ship with (application.log.%d.%i.gz), for example application.log.2026-12-02.0.gz.
     */
    public static final String ROLLED_LOG_FILE_NAME_PATTERN =
        "(application|h2|h2-server)\\.log(\\.\\d+([.\\-_]\\d+)*)?(\\.(gz|zip))?";

    /** Default for {@value #MAX_FILE_SIZE_PROPERTY}: 100 MB. */
    public static final long DEFAULT_MAX_FILE_SIZE = 100L * 1024 * 1024;

    private Pattern allowedLogFileName = Pattern.compile(DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN);

    private long maxFileSize = DEFAULT_MAX_FILE_SIZE;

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
     * Sets the regular expression that the name (not the path) of a listed or downloaded log file must match in full.
     * A blank value keeps {@link #DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN}. Whatever the pattern, files are only ever
     * listed or downloaded from {user.dir}/logs.
     *
     * @param allowedLogFileNamePattern the regular expression, from {@value #ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY}
     * @throws IllegalArgumentException if the value is not a valid regular expression
     */
    @Value("${" + ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + ":}")
    public void setAllowedLogFileNamePattern(String allowedLogFileNamePattern) {
        if (StringUtils.isBlank(allowedLogFileNamePattern)) {
            this.allowedLogFileName = Pattern.compile(DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN);
            return;
        }
        try {
            this.allowedLogFileName = Pattern.compile(allowedLogFileNamePattern);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("Property " + ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY + " is not a valid "
                + "regular expression [" + allowedLogFileNamePattern + "]", e);
        }
        if (!DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN.equals(allowedLogFileNamePattern)) {
            LOG.warn("Property {} overrides the default allowed log file name pattern [{}] with [{}]. Log files are "
                    + "still only listed and downloaded from the logs directory.", ALLOWED_LOG_FILE_NAME_PATTERN_PROPERTY,
                DEFAULT_ALLOWED_LOG_FILE_NAME_PATTERN, allowedLogFileNamePattern);
        }
    }

    /**
     * Sets the largest log file, in bytes, that may be listed or downloaded. The maxFileSize request parameter can
     * only lower this limit. A value of zero or less keeps {@link #DEFAULT_MAX_FILE_SIZE}.
     *
     * @param maxFileSize the limit in bytes, from {@value #MAX_FILE_SIZE_PROPERTY}
     */
    @Value("${" + MAX_FILE_SIZE_PROPERTY + ":" + DEFAULT_MAX_FILE_SIZE + "}")
    public void setMaxFileSize(long maxFileSize) {
        this.maxFileSize = maxFileSize > 0 ? maxFileSize : DEFAULT_MAX_FILE_SIZE;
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
            Path logsDirectory = logsDirectory();

            // If directory does not exist then return nothing
            if (!Files.isDirectory(logsDirectory)) {
                return new ResponseEntity(HttpStatus.NO_CONTENT);
            }
            Path logsRoot = logsDirectory.toRealPath();
            long sizeLimit = sizeLimit(maxFileSizeInBytes);

            List<Path> entries;
            try (Stream<Path> stream = Files.list(logsDirectory)) {
                entries = stream.collect(Collectors.toList());
            }

            // Put the downloadable files in a Map of file name to path
            Map<String, String> files = new HashMap<>();
            for (Path entry : entries) {
                try {
                    Path target = entry.toRealPath();
                    if (isDownloadable(target, logsRoot) && Files.size(target) < sizeLimit) {
                        files.put(entry.getFileName().toString(), entry.toAbsolutePath().toString());
                    }
                } catch (IOException e) {
                    // the file went away, or is a broken link, while listing
                    LOG.debug("Not listing log file [{}]", entry, e);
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
     * Returns 403 if the file is outside {user.dir}/logs or its name is not allowed, 404 if it does not exist,
     * and 413 if it is not smaller than the size limit. Error bodies are short and generic; the detail is logged.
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
            Path logsDirectory = logsDirectory();
            Path requested = Path.of(fullFilePath).toAbsolutePath().normalize();

            // Refuse anything outside the logs directory before touching the file system, so the response
            // cannot be used to find out which files exist elsewhere.
            if (!requested.startsWith(logsDirectory)
                && !(Files.isDirectory(logsDirectory) && requested.startsWith(logsDirectory.toRealPath()))) {
                return refuse(HttpStatus.FORBIDDEN, "The log file is not permitted to be downloaded.",
                    fullFilePath, "outside the logs directory " + logsDirectory);
            }

            Path target;
            try {
                // resolves symbolic links, and fails if the file or the logs directory does not exist
                target = requested.toRealPath();
            } catch (NoSuchFileException e) {
                return refuse(HttpStatus.NOT_FOUND, "The log file does not exist.", fullFilePath, "it does not exist");
            }
            Path logsRoot = logsDirectory.toRealPath();

            if (!isDownloadable(target, logsRoot)) {
                return refuse(HttpStatus.FORBIDDEN, "The log file is not permitted to be downloaded.",
                    fullFilePath, "resolved to [" + target + "], which is not an allowed log file in " + logsRoot);
            }

            long size = Files.size(target);
            long sizeLimit = sizeLimit(maxFileSizeInBytes);
            if (size >= sizeLimit) {
                return refuse(HttpStatus.PAYLOAD_TOO_LARGE,
                    "The log file is too big to download. Maximum size allowed is " + sizeLimit + " bytes.",
                    fullFilePath, "it is " + size + " bytes");
            }

            LOG.info("Log file download: user=[{}] file=[{}] size=[{}]", currentUser(), target, size);

            // the file is opened when the response is written, so an abandoned response does not leave it open
            StreamingResponseBody body = outputStream -> {
                try (InputStream inputStream = Files.newInputStream(target)) {
                    inputStream.transferTo(outputStream);
                }
            };
            return ResponseEntity
                .ok()
                .headers(headers -> headers.setContentDisposition(attachment(target.getFileName().toString())))
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(size)
                .body(body);
        } catch (InvalidPathException e) {
            return refuse(HttpStatus.FORBIDDEN, "The log file is not permitted to be downloaded.",
                fullFilePath, "it is not a valid path");
        } catch (Exception e) {
            LOG.error("Something has gone wrong when trying to download the file [{}]", fullFilePath, e);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Something has gone wrong when trying to download the log file.");
        }
    }

    /**
     * @param target a real path, with symbolic links resolved
     * @param logsRoot the real path of the logs directory
     * @return true if target is a regular file under logsRoot whose name matches the allowed log file name pattern
     */
    private boolean isDownloadable(Path target, Path logsRoot) {
        return target.startsWith(logsRoot)
            && Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)
            && this.allowedLogFileName.matcher(target.getFileName().toString()).matches();
    }

    private Path logsDirectory() {
        return Path.of(System.getProperty("user.dir"), "logs").toAbsolutePath().normalize();
    }

    private long sizeLimit(long maxFileSizeInBytes) {
        return Math.min(maxFileSizeInBytes, this.maxFileSize);
    }

    /**
     * A quoted and escaped attachment file name. Non-ASCII names are also sent RFC 5987 encoded (filename*).
     */
    private static ContentDisposition attachment(String filename) {
        ContentDisposition.Builder builder = ContentDisposition.attachment();
        return (StandardCharsets.US_ASCII.newEncoder().canEncode(filename)
            ? builder.filename(filename)
            : builder.filename(filename, StandardCharsets.UTF_8)).build();
    }

        private static String currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null ? authentication.getName() : null;
    }

    private static ResponseEntity<StreamingResponseBody> refuse(HttpStatus status, String message,
                                                                String fullFilePath, String reason) {
        LOG.warn("Refused to download the log file [{}] for user [{}]: {}", fullFilePath, currentUser(), reason);
        return errorResponse(status, message);
    }

    private static ResponseEntity<StreamingResponseBody> errorResponse(HttpStatus status, String message) {
        return ResponseEntity
            .status(status)
            .contentType(MediaType.TEXT_PLAIN)
            .body(outputStream -> outputStream.write(message.getBytes(StandardCharsets.UTF_8)));
    }
}
