/*
 * Static Squash Server --- a HTTP server for archived content
 *
 * Copyright (C) 2026 Parkhomenko Stanislav
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package ru.devaarno.staticsquashserver.contentprovider;

import io.helidon.common.uri.UriQuery;
import io.helidon.http.Header;
import io.helidon.http.ServerResponseHeaders;
import io.helidon.http.ServerResponseTrailers;
import io.helidon.http.Status;
import io.helidon.webserver.http.ServerResponse;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.function.UnaryOperator;

/**
 * Minimal {@link ServerResponse} test double capturing status, headers and body bytes.
 */
final class FakeServerResponse implements ServerResponse {

    private final ServerResponseHeaders headers = ServerResponseHeaders.create();
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private Status status = Status.OK_200;
    private boolean sent;

    @Override
    public ServerResponse status(final Status status) {
        this.status = status;
        return this;
    }

    @Override
    public Status status() {
        return status;
    }

    @Override
    public ServerResponse header(final Header header) {
        headers.add(header);
        return this;
    }

    @Override
    public void send() {
        sent = true;
    }

    @Override
    public void send(final byte[] bytes) {
        sent = true;
        body.write(bytes, 0, bytes.length);
    }

    @Override
    public void send(final Object entity) {
        sent = true;
    }

    @Override
    public boolean isSent() {
        return sent;
    }

    @Override
    public OutputStream outputStream() {
        return body;
    }

    @Override
    public long bytesWritten() {
        return body.size();
    }

    @Override
    public ServerResponse whenSent(final Runnable callback) {
        return this;
    }

    @Override
    public ServerResponse reroute(final String path) {
        return this;
    }

    @Override
    public ServerResponse reroute(final String path, final UriQuery query) {
        return this;
    }

    @Override
    public ServerResponse next() {
        return this;
    }

    @Override
    public ServerResponseHeaders headers() {
        return headers;
    }

    @Override
    public ServerResponseTrailers trailers() {
        throw new UnsupportedOperationException("trailers are not supported by the test double");
    }

    @Override
    public void streamResult(final String result) {
        // no-op for the test double
    }

    @Override
    public void streamFilter(final UnaryOperator<OutputStream> filter) {
        // no-op for the test double
    }

    byte[] body() {
        return body.toByteArray();
    }
}
