package org.nuxeo.onedrive.client;

import com.eclipsesource.json.JsonObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class UploadSessionTest {

    @Test
    public void testGetUploadStatusWithoutAuthorizationHeader() throws Exception {
        final Set<RequestHeader> sent = new HashSet<>();
        final RequestExecutor executor = new JavaNetRequestExecutor("ACCESS_TOKEN_TEST") {
            @Override
            public Response doGet(final URL url, final Set<RequestHeader> headers) {
                assertEquals("https://example.com/upload", url.toString());
                sent.addAll(headers);
                return new Response(new ByteArrayInputStream(
                        "{\"nextExpectedRanges\":[\"0-\"]}".getBytes(StandardCharsets.UTF_8))) {
                    @Override
                    public int getStatusCode() {
                        return 200;
                    }

                    @Override
                    public String getStatusMessage() {
                        return "OK";
                    }

                    @Override
                    public String getLocation() {
                        return null;
                    }

                    @Override
                    public String getHeader(final String header) {
                        return null;
                    }
                };
            }
        };
        final UploadSession session = new UploadSession(new OneDriveBasicAPI(executor),
                new JsonObject().add("uploadUrl", "https://example.com/upload"));
        assertEquals("0-", session.getUploadStatus().getNextExpectedRange());
        assertTrue(sent.stream().noneMatch(header -> "Authorization".equalsIgnoreCase(header.getKey())));
    }
}
