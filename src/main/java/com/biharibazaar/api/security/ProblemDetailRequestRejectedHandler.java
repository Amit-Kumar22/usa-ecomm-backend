package com.biharibazaar.api.security;

import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.ProblemDetailFactory;
import com.biharibazaar.api.common.error.ProblemResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * URLs refused by Spring Security's firewall (double slashes, encoded slashes, path traversal) get a
 * clear 400 problem response instead of being forwarded to /error, which would surface as a misleading 401.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProblemDetailRequestRejectedHandler implements RequestRejectedHandler {

    private final ProblemDetailFactory problemFactory;
    private final ProblemResponseWriter responseWriter;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       RequestRejectedException requestRejectedException) throws IOException {
        log.info("Rejected request URL: {}", requestRejectedException.getMessage());
        responseWriter.write(response, problemFactory.create(ErrorCode.MALFORMED_REQUEST,
                "The request URL is not allowed (check for double slashes such as '//api').", null));
    }
}
