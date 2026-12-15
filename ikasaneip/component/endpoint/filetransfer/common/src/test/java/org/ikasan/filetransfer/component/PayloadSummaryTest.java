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
package org.ikasan.filetransfer.component;

import org.ikasan.filetransfer.FilePayloadAttributeNames;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Test the payload summaries and sizes that error reporting and wiretap use in place of a file's content.
 *
 * @author Ikasan Development Team
 */
public class PayloadSummaryTest
{
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void default_payload_summary_has_id_file_name_and_size_but_not_content()
    {
        byte[] content = new byte[1024 * 1024];
        Arrays.fill(content, (byte) 'Z');
        DefaultPayload payload = new DefaultPayload("payload-1", content);
        payload.setAttribute(FilePayloadAttributeNames.FILE_NAME, "large.out");
        payload.setAttribute(FilePayloadAttributeNames.RELATIVE_PATH, "in/today");

        String summary = payload.getPayloadSummary();

        Assert.assertTrue(summary, summary.contains("payload-1"));
        Assert.assertTrue(summary, summary.contains("fileName=large.out"));
        Assert.assertTrue(summary, summary.contains("relativePath=in/today"));
        Assert.assertTrue(summary, summary.contains("size=1048576 bytes"));
        Assert.assertFalse("summary must not hold the content", summary.contains("ZZZ"));
        Assert.assertTrue(summary, summary.length() < 200);
        Assert.assertEquals(1048576L, payload.getPayloadSize());
    }

    @Test
    public void file_payload_summary_has_id_file_and_size_without_reading_the_file() throws Exception
    {
        Path file = folder.newFile("large.out").toPath();
        Files.write(file, new byte[4096]);
        Map<String, String> attributes = new HashMap<>();
        attributes.put(FilePayloadAttributeNames.FILE_NAME, "large.out");
        FilePayload payload = new FilePayload("payload-2", attributes, file);

        String summary = payload.getPayloadSummary();

        Assert.assertTrue(summary, summary.contains("payload-2"));
        Assert.assertTrue(summary, summary.contains("fileName=large.out"));
        Assert.assertTrue(summary, summary.contains(file.toString()));
        Assert.assertTrue(summary, summary.contains("size=4096 bytes"));
        Assert.assertEquals(4096L, payload.getPayloadSize());
    }

    @Test
    public void file_payload_summary_when_file_is_gone()
    {
        Path missing = folder.getRoot().toPath().resolve("missing.out");
        FilePayload payload = new FilePayload("payload-3", new HashMap<>(), missing);

        String summary = payload.getPayloadSummary();

        Assert.assertTrue(summary, summary.contains("size=unknown"));
        Assert.assertEquals(-1L, payload.getPayloadSize());
    }
}
