package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core AUTH — inscription, connexion, jetons, sessions.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class AuthKernelClient extends KernelServiceClient {

    public AuthKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/auth");
    }
}
