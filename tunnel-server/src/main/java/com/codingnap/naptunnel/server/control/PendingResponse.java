package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.common.dto.HttpResponseMeta;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Tracks an in-flight proxied HTTP request waiting on response headers and streamed body chunks.
 */
public final class PendingResponse {

    public static final class StreamItem {
        public static final StreamItem EOF = new StreamItem(null, null, 0);

        private final byte[] chunk;
        private final String errorMessage;
        private final int errorStatus;

        private StreamItem(byte[] chunk, String errorMessage, int errorStatus) {
            this.chunk = chunk;
            this.errorMessage = errorMessage;
            this.errorStatus = errorStatus;
        }

        public static StreamItem chunk(byte[] data) {
            return new StreamItem(data, null, 0);
        }

        public static StreamItem error(int status, String message) {
            return new StreamItem(null, message, status);
        }

        public boolean isEof() {
            return this == EOF;
        }

        public boolean isError() {
            return errorMessage != null;
        }

        public byte[] chunk() {
            return chunk;
        }

        public String errorMessage() {
            return errorMessage;
        }

        public int errorStatus() {
            return errorStatus;
        }
    }

    private final CompletableFuture<HttpResponseMeta> headersFuture = new CompletableFuture<>();
    private final BlockingQueue<StreamItem> bodyQueue = new LinkedBlockingQueue<>();

    public void onHeaders(HttpResponseMeta meta) {
        headersFuture.complete(meta);
    }

    public void onChunk(byte[] data) {
        if (data != null && data.length > 0) {
            bodyQueue.offer(StreamItem.chunk(data));
        }
    }

    public void onEnd() {
        bodyQueue.offer(StreamItem.EOF);
    }

    public void fail(int statusCode, String message) {
        TunnelProxyException ex = new TunnelProxyException(statusCode, message);
        if (!headersFuture.completeExceptionally(ex)) {
            bodyQueue.offer(StreamItem.error(statusCode, message));
        }
    }

    public HttpResponseMeta awaitHeaders(long timeoutMs)
            throws InterruptedException, ExecutionException, TimeoutException {
        return headersFuture.get(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public StreamItem pollChunk(long timeoutMs) throws InterruptedException {
        return bodyQueue.poll(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public static final class TunnelProxyException extends RuntimeException {
        private final int statusCode;

        public TunnelProxyException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public int statusCode() {
            return statusCode;
        }
    }
}
