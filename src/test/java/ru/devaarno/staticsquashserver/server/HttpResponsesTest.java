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
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link HttpResponses}, the central factory of HTTP error responses.
 *
 * <p>Verifies that status and body are configured correctly for the 500 and 503
 * error paths, which is the DRY refactor output shared by {@code ContentProvider}
 * and {@code ArchiveWebServer}.</p>
 */
class HttpResponsesTest {

    private final ServerResponse response = mock(ServerResponse.class);

    @Test
    void sendErrorSetsStatusAndSendsMessage() {
        HttpResponses.sendError(response, Status.INTERNAL_SERVER_ERROR_500, "boom");

        verify(response).status(Status.INTERNAL_SERVER_ERROR_500);
        verify(response).send("boom");
    }

    @Test
    void serviceUnavailableSends503WithBody() {
        HttpResponses.serviceUnavailable(response);

        verify(response).status(Status.SERVICE_UNAVAILABLE_503);
        verify(response).send("Service temporarily unavailable.");
    }
}
