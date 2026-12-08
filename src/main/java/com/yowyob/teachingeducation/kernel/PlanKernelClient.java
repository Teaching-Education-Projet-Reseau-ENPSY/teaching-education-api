package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core PLAN — plans d'abonnement et souscriptions.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class PlanKernelClient extends KernelServiceClient {

    public PlanKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/plans");
    }
}
