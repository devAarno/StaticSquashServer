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

package ru.devaarno.staticsquashserver.server;

import io.helidon.http.Status;
import io.helidon.webserver.http.ServerResponse;

import static io.helidon.http.Status.SERVICE_UNAVAILABLE_503;

/**
 * Central factory for HTTP error responses.
 *
 * <p>Status and headers must be configured <em>before</em> {@code send()} or
 * {@code outputStream()} is invoked; once the response is committed they can no
 * longer be changed. All helpers here are meant to be called only while the
 * response is still uncommitted.</p>
 */
public final class HttpResponses {

    private static final String SERVICE_UNAVAILABLE_BODY = "Service temporarily unavailable.";

    private HttpResponses() {
    }

    /**
     * Sends an error response with the given status and message body.
     *
     * @param response the uncommitted server response
     * @param status   the HTTP status to send
     * @param message  the plain-text body
     */
    public static void sendError(final ServerResponse response, final Status status, final String message) {
        response.status(status);
        response.send(message);
    }

    /**
     * Sends a {@code 503 Service Unavailable} response.
     *
     * @param response the uncommitted server response
     */
    public static void serviceUnavailable(final ServerResponse response) {
        sendError(response, SERVICE_UNAVAILABLE_503, SERVICE_UNAVAILABLE_BODY);
    }
}
