package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core KYC — vérification de pièces d'identité.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class KycKernelClient extends KernelServiceClient {

    public KycKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/kyc");
    }
}
