package com.activiti.extension.api;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class McpEndpointControllerTest {

    /** Records the request/response passed to {@link #service}. */
    static class RecordingServlet extends HttpServlet {
        boolean serviceCalled;
        HttpServletRequest seenRequest;
        HttpServletResponse seenResponse;

        @Override
        public void service(HttpServletRequest req, HttpServletResponse resp) {
            this.serviceCalled = true;
            this.seenRequest = req;
            this.seenResponse = resp;
        }
    }

    @Test
    void delegates_request_to_transport_servlet() throws Exception {
        RecordingServlet transport = new RecordingServlet();
        McpEndpointController controller = new McpEndpointController(transport);
        HttpServletRequest req = Mockito.mock(HttpServletRequest.class);
        HttpServletResponse resp = Mockito.mock(HttpServletResponse.class);

        controller.handle(req, resp);

        assertTrue(transport.serviceCalled, "controller should delegate to the MCP transport servlet");
        assertSame(req, transport.seenRequest);
        assertSame(resp, transport.seenResponse);
    }
}
