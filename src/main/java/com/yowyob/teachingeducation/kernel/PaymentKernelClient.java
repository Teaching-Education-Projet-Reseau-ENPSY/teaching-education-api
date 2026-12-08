package com.yowyob.teachingeducation.kernel;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Core PAYMENT — sessions de paiement, wallets, séquestre, retraits.
 *
 * Endpoints disponibles : API_USAGE.md. Mode d'emploi : {@link KernelServiceClient}.
 */
@Component
public class PaymentKernelClient extends KernelServiceClient {

    public PaymentKernelClient(WebClient kernelWebClient) {
        super(kernelWebClient, "/api/payments");
    }
}
