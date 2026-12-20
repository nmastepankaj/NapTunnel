package com.codingnap.naptunnel.cli.client;

import com.codingnap.naptunnel.cli.ui.ConsolePrinter;
import com.codingnap.naptunnel.common.dto.HttpErrorMeta;
import com.codingnap.naptunnel.common.dto.HttpRequestMeta;
import com.codingnap.naptunnel.common.dto.HttpResponseMeta;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import com.codingnap.naptunnel.common.util.HeaderFilter;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Forwards an incoming tunneled HTTP request to the local service and streams the response frames back.
 */
public final class LocalHttpForwarder {

    private final HttpClient httpClient;
    private final String localHost;
    private final int localPort;

    public LocalHttpForwarder(String localHost, int localPort) {
        this.localHost = localHost;
        this.localPort = localPort;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public void forward(
            UUID requestId,
            HttpRequestMeta meta,
            byte[] requestBody,
            Consumer<TunnelFrame> frameSender
    ) {
        long startNanos = System.nanoTime();
        String pathWithQuery = meta.path() + (meta.query() != null && !meta.query().isEmpty() ? "?" + meta.query() : "");
        try {
            URI targetUri = URI.create("http://" + localHost + ":" + localPort + pathWithQuery);

            HttpRequest.BodyPublisher bodyPublisher = (requestBody != null && requestBody.length > 0)
                    ? HttpRequest.BodyPublishers.ofByteArray(requestBody)
                    : HttpRequest.BodyPublishers.noBody();

            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(targetUri)
                    .timeout(Duration.ofSeconds(25))
                    .method(meta.method(), bodyPublisher);

            if (meta.headers() != null) {
                for (Map.Entry<String, List<String>> entry : meta.headers().entrySet()) {
                    String headerName = entry.getKey();
                    if (HeaderFilter.isRestrictedForJavaHttpClient(headerName)) {
                        continue;
                    }
                    for (String val : entry.getValue()) {
                        reqBuilder.header(headerName, val);
                    }
                }
            }

            HttpResponse<InputStream> localResponse = httpClient.send(
                    reqBuilder.build(),
                    HttpResponse.BodyHandlers.ofInputStream()
            );

            int status = localResponse.statusCode();
            Map<String, List<String>> safeHeaders = HeaderFilter.filterHopByHop(localResponse.headers().map());
            HttpResponseMeta resMeta = new HttpResponseMeta(status, safeHeaders);

            frameSender.accept(TunnelFrame.dataMeta(FrameType.HTTP_RES_START, requestId, FrameCodec.toJson(resMeta)));

            try (InputStream resStream = localResponse.body()) {
                byte[] buffer = new byte[ProtocolConstants.CHUNK_SIZE];
                int read;
                while ((read = resStream.read(buffer)) != -1) {
                    byte[] chunk = Arrays.copyOf(buffer, read);
                    frameSender.accept(TunnelFrame.dataChunk(FrameType.HTTP_RES_CHUNK, requestId, chunk));
                }
            }

            frameSender.accept(TunnelFrame.dataEnd(FrameType.HTTP_RES_END, requestId));

            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            ConsolePrinter.printRequest(meta.method(), pathWithQuery, status, durationMs);
        } catch (Exception e) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            String msg = "Failed to reach local service http://" + localHost + ":" + localPort
                    + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")";
            ConsolePrinter.printRequest(meta.method(), pathWithQuery, 502, durationMs);
            ConsolePrinter.printError(msg);

            HttpErrorMeta err = new HttpErrorMeta(502, msg);
            frameSender.accept(TunnelFrame.dataMeta(FrameType.HTTP_RES_ERROR, requestId, FrameCodec.toJson(err)));
        }
    }
}
